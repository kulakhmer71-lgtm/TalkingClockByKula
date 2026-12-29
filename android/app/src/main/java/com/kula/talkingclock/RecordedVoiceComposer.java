package com.kula.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Arrays;
import java.util.Comparator;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;

/** Runtime PCM joiner shared by all selected recorded voice profiles. Chimes and explicit pauses remain separate. */
final class RecordedVoiceComposer {
    private static final int OUTPUT_RATE = 44100;
    private static final long MAX_COMPOSED_CACHE_BYTES = 32L * 1024L * 1024L;
    // Bound decoded PCM retained in RAM; the selected profile can contain over 120 clips.
    private static final long MAX_DECODE_CACHE_BYTES = 24L * 1024L * 1024L;
    // Decoded PCM is reused across announcements; decoding MP3 on every button press
    // caused a noticeable 1-2 second start delay.
    private static final Map<String, FutureTask<Decoded>> DECODE_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> DECODE_CACHE_LAST_ACCESS = new ConcurrentHashMap<>();
    private static final Object DECODE_CACHE_LOCK = new Object();
    private static final Set<String> PREWARMED_PROFILES = Collections.synchronizedSet(new HashSet<String>());

    static final class Result {
        final List<String> queue;
        final int[] pauseIndexes;
        final long[] pauseDurations;
        final List<File> files;
        final String error;
        Result(List<String> q, int[] p, long[] d, List<File> f, String e) {
            queue=q; pauseIndexes=p; pauseDurations=d; files=f; error=e;
        }
    }

    static void prewarm(Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        final String profile = TimeAudioPlayer.normalizeVoiceProfile(app.getSharedPreferences(
                TimeAudioPlayer.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(TimeAudioPlayer.KEY_VOICE_PROFILE, "rose"));
        String selectedFolder = "audio/voices/" + profile + "/";
        // Keep only the selected voice's decoded PCM in memory. Switching among
        // ten voices must not accumulate every profile's full decoded recording set.
        for (String cachedAsset : new ArrayList<>(DECODE_CACHE.keySet())) {
            if (!cachedAsset.startsWith(selectedFolder)) {
                DECODE_CACHE.remove(cachedAsset);
                DECODE_CACHE_LAST_ACCESS.remove(cachedAsset);
            }
        }
        for (String cachedProfile : new ArrayList<>(PREWARMED_PROFILES)) {
            if (!profile.equals(cachedProfile)) PREWARMED_PROFILES.remove(cachedProfile);
        }
        if (!PREWARMED_PROFILES.add(profile)) return;
        Thread warmThread = new Thread(() -> {
            try {
                String folder = "audio/voices/" + profile;
                String[] assets = app.getAssets().list(folder);
                if (assets == null) return;
                for (String name : assets) {
                    // A profile can change while this background prewarm is running.
                    // Stop the old worker promptly instead of decoding clips for a
                    // voice the user has already left.
                    String activeProfile = TimeAudioPlayer.normalizeVoiceProfile(
                            app.getSharedPreferences(TimeAudioPlayer.PREFS_NAME, Context.MODE_PRIVATE)
                                    .getString(TimeAudioPlayer.KEY_VOICE_PROFILE, "rose"));
                    if (!profile.equals(activeProfile)) return;
                    if (name != null && name.toLowerCase(java.util.Locale.US).endsWith(".mp3")) {
                        try { decodeCached(app, folder + "/" + name); }
                        catch (Throwable ignored) { }
                    }
                }
            } catch (Throwable ignored) { }
        }, "SelectedVoicePrewarm");
        warmThread.setDaemon(true);
        warmThread.start();
    }

    static Result compose(Context context, List<String> original, int[] pauseIndexes,
                          long[] pauseDurations, File cacheDir) {
        List<String> output = new ArrayList<>();
        List<File> generated = new ArrayList<>();
        List<Integer> mappedPauseIndexes = new ArrayList<>();
        List<Long> mappedPauseDurations = new ArrayList<>();
        Set<Integer> splitAfter = new HashSet<>();
        if (pauseIndexes != null && pauseDurations != null) {
            for (int i=0; i<Math.min(pauseIndexes.length,pauseDurations.length); i++) {
                if (pauseDurations[i] > 0) splitAfter.add(pauseIndexes[i]);
            }
        }
        int[] oldToNew = new int[original.size()];
        File composedCacheDir = new File(cacheDir, "recorded_voice_composed_v5_44100_original_edges");
        if (!composedCacheDir.exists() && !composedCacheDir.mkdirs()) {
            return new Result(new ArrayList<>(original), pauseIndexes, pauseDurations,
                    new ArrayList<File>(), "Unable to create composed voice cache");
        }
        long appUpdateTime = 0L;
        try {
            appUpdateTime = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (Throwable ignored) { }
        String queueKey = buildQueueCacheKey(original, pauseIndexes, pauseDurations, appUpdateTime);
        try {
            int i=0;
            while (i<original.size()) {
                String path=original.get(i);
                if (!isRecordedVoice(path)) {
                    oldToNew[i]=output.size();
                    output.add(path);
                    i++;
                    continue;
                }
                int start=i;
                int end=i;
                while (end+1<original.size() && isRecordedVoice(original.get(end+1))
                        && !splitAfter.contains(end)) end++;
                for (int j=start;j<=end;j++) oldToNew[j]=output.size();
                if (end>start) {
                    File cachedWav = new File(composedCacheDir,
                            queueKey + "_" + start + "_" + end + ".wav");
                    if (!cachedWav.isFile() || cachedWav.length() <= 44L) {
                        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
                        for (int j=start;j<=end;j++) {
                            Decoded decoded=decodeCached(context, original.get(j));
                            byte[] normalized=toMono44100(decoded.pcm, decoded.sampleRate,
                                    decoded.channels, decoded.encoding);
                            pcm.write(normalized);
                        }
                        File pendingWav = File.createTempFile("rose_join_", ".part", composedCacheDir);
                        try {
                            writeWav(pendingWav, pcm.toByteArray(), OUTPUT_RATE);
                            if (cachedWav.exists() && !cachedWav.delete()) {
                                throw new IOException("Unable to replace composed voice cache");
                            }
                            if (!pendingWav.renameTo(cachedWav)) {
                                throw new IOException("Unable to finalize composed voice cache");
                            }
                        } finally {
                            if (pendingWav.exists()) pendingWav.delete();
                        }
                    }
                    cachedWav.setLastModified(System.currentTimeMillis());
                    output.add("file:"+cachedWav.getAbsolutePath());
                } else {
                    output.add(path);
                }
                i=end+1;
            }
            if (pauseIndexes != null && pauseDurations != null) {
                for (int pauseIndex=0;pauseIndex<Math.min(pauseIndexes.length,pauseDurations.length);pauseIndex++) {
                    int old=pauseIndexes[pauseIndex];
                    if (old>=0 && old<oldToNew.length && pauseDurations[pauseIndex]>0) {
                        mappedPauseIndexes.add(oldToNew[old]);
                        mappedPauseDurations.add(pauseDurations[pauseIndex]);
                    }
                }
            }
            int[] p=new int[mappedPauseIndexes.size()];
            long[] d=new long[mappedPauseDurations.size()];
            for(int mapped=0;mapped<p.length;mapped++){p[mapped]=mappedPauseIndexes.get(mapped);d[mapped]=mappedPauseDurations.get(mapped);}
            trimComposedCache(composedCacheDir);
            return new Result(output,p,d,generated,null);
        } catch (Throwable error) {
            for(File f:generated) try{f.delete();}catch(Throwable ignored){}
            return new Result(new ArrayList<>(original), pauseIndexes, pauseDurations,
                    new ArrayList<File>(), error.getClass().getSimpleName()+": "+error.getMessage());
        }
    }

    private static String buildQueueCacheKey(List<String> queue, int[] pauseIndexes,
                                             long[] pauseDurations, long appUpdateTime) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // Invalidate composed WAVs after an app update so changed voice assets
            // are never shadowed by files cached by an older installed version.
            digest.update(("app-update:" + appUpdateTime).getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            for (String item : queue) {
                digest.update((item == null ? "" : item).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            }
            if (pauseIndexes != null) {
                for (int value : pauseIndexes) {
                    digest.update((value + ",").getBytes(StandardCharsets.UTF_8));
                }
            }
            digest.update((byte) 1);
            if (pauseDurations != null) {
                for (long value : pauseDurations) {
                    digest.update((value + ",").getBytes(StandardCharsets.UTF_8));
                }
            }
            byte[] hash = digest.digest();
            StringBuilder result = new StringBuilder(64);
            for (byte value : hash) result.append(String.format(java.util.Locale.US, "%02x", value & 0xff));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static void trimComposedCache(File directory) {
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".wav"));
        if (files == null || files.length == 0) return;
        long total = 0L;
        for (File file : files) total += Math.max(0L, file.length());
        if (total <= MAX_COMPOSED_CACHE_BYTES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (File file : files) {
            if (total <= MAX_COMPOSED_CACHE_BYTES) break;
            long size = Math.max(0L, file.length());
            if (file.delete()) total -= size;
        }
    }

    private static boolean isRecordedVoice(String path) {
        return path != null && path.startsWith("audio/voices/")
                && path.toLowerCase(java.util.Locale.US).endsWith(".mp3");
    }

    private static final class Decoded {
        final byte[] pcm; final int sampleRate, channels, encoding;
        Decoded(byte[] p,int r,int c,int e){pcm=p;sampleRate=r;channels=c;encoding=e;}
    }

    private static Decoded decodeCached(Context context, String assetPath) throws Exception {
        FutureTask<Decoded> task = DECODE_CACHE.get(assetPath);
        if (task == null) {
            FutureTask<Decoded> created = new FutureTask<>(() -> decodeUncached(context, assetPath));
            task = ((ConcurrentHashMap<String, FutureTask<Decoded>>) DECODE_CACHE).putIfAbsent(assetPath, created);
            if (task == null) {
                task = created;
                created.run();
            }
        }
        try {
            Decoded decoded = task.get();
            DECODE_CACHE_LAST_ACCESS.put(assetPath, System.currentTimeMillis());
            trimDecodedCache(assetPath);
            return decoded;
        } catch (java.util.concurrent.ExecutionException error) {
            DECODE_CACHE.remove(assetPath, task);
            DECODE_CACHE_LAST_ACCESS.remove(assetPath);
            Throwable cause = error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw new IOException("Unable to decode " + assetPath, cause);
        }
    }

    /**
     * Keep the most recently used decoded clips in memory, evicting older
     * completed entries when the selected profile's PCM cache exceeds its budget.
     * In-flight decodes are never evicted, and callers retain their local result.
     */
    private static void trimDecodedCache(String protectedAsset) {
        synchronized (DECODE_CACHE_LOCK) {
            List<String> completedKeys = new ArrayList<>();
            long totalBytes = 0L;
            for (Map.Entry<String, FutureTask<Decoded>> entry : DECODE_CACHE.entrySet()) {
                FutureTask<Decoded> task = entry.getValue();
                if (!task.isDone()) continue;
                try {
                    Decoded decoded = task.get();
                    long bytes = decoded == null || decoded.pcm == null ? 0L : decoded.pcm.length;
                    totalBytes += bytes;
                    completedKeys.add(entry.getKey());
                } catch (Throwable failedDecode) {
                    DECODE_CACHE.remove(entry.getKey(), task);
                    DECODE_CACHE_LAST_ACCESS.remove(entry.getKey());
                }
            }
            if (totalBytes <= MAX_DECODE_CACHE_BYTES) return;
            Collections.sort(completedKeys, (left, right) ->
                    Long.compare(
                            DECODE_CACHE_LAST_ACCESS.getOrDefault(left, 0L),
                            DECODE_CACHE_LAST_ACCESS.getOrDefault(right, 0L)));
            for (String key : completedKeys) {
                if (totalBytes <= MAX_DECODE_CACHE_BYTES) break;
                if (protectedAsset.equals(key)) continue;
                FutureTask<Decoded> task = DECODE_CACHE.get(key);
                if (task == null || !task.isDone()) continue;
                try {
                    Decoded decoded = task.get();
                    long bytes = decoded == null || decoded.pcm == null ? 0L : decoded.pcm.length;
                    if (DECODE_CACHE.remove(key, task)) {
                        DECODE_CACHE_LAST_ACCESS.remove(key);
                        totalBytes -= bytes;
                    }
                } catch (Throwable ignored) {
                    DECODE_CACHE.remove(key, task);
                    DECODE_CACHE_LAST_ACCESS.remove(key);
                }
            }
        }
    }

    private static Decoded decodeUncached(Context context, String assetPath) throws Exception {
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        int sampleRate=OUTPUT_RATE, channels=1, encoding=2;
        try {
            AssetFileDescriptor afd=context.getAssets().openFd(assetPath);
            try { extractor.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength()); }
            finally { afd.close(); }
            int track=-1; MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null && mime.startsWith("audio/")){track=i;format=f;break;}
            }
            if(track<0 || format==null) throw new IOException("No audio track: "+assetPath);
            extractor.selectTrack(track);
            sampleRate=format.containsKey(MediaFormat.KEY_SAMPLE_RATE)?format.getInteger(MediaFormat.KEY_SAMPLE_RATE):OUTPUT_RATE;
            channels=format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?format.getInteger(MediaFormat.KEY_CHANNEL_COUNT):1;
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format,null,null,0); codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            boolean inputDone=false, outputDone=false;
            long deadline=System.currentTimeMillis()+20000L;
            while(!outputDone && System.currentTimeMillis()<deadline){
                if(!inputDone){
                    int in=codec.dequeueInputBuffer(10000);
                    if(in>=0){
                        ByteBuffer b=codec.getInputBuffer(in);
                        int size=extractor.readSampleData(b,0);
                        if(size<0){codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else {codec.queueInputBuffer(in,0,size,extractor.getSampleTime(),0);extractor.advance();}
                    }
                }
                int out=codec.dequeueOutputBuffer(info,10000);
                if(out>=0){
                    ByteBuffer b=codec.getOutputBuffer(out);
                    if(b!=null && info.size>0){
                        b.position(info.offset); b.limit(info.offset+info.size);
                        byte[] chunk=new byte[info.size]; b.get(chunk); output.write(chunk);
                    }
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) outputDone=true;
                    codec.releaseOutputBuffer(out,false);
                } else if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat outFormat=codec.getOutputFormat();
                    if(outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate=outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if(outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels=outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if(Build.VERSION.SDK_INT>=24 && outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding=outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING);
                }
            }
            if(!outputDone) throw new IOException("Decoder timeout: "+assetPath);
            if(output.size()==0) throw new IOException("Empty decoded audio: "+assetPath);
            Log.i("RecordedVoiceComposer", "DECODE_FORMAT asset=" + assetPath
                    + " sampleRate=" + sampleRate + " channels=" + channels
                    + " pcmEncoding=" + encoding + " decodedBytes=" + output.size());
            return new Decoded(output.toByteArray(),sampleRate,channels,encoding);
        } finally {
            if(codec!=null){try{codec.stop();}catch(Throwable ignored){}try{codec.release();}catch(Throwable ignored){}}
            extractor.release();
        }
    }

    private static byte[] toMono44100(byte[] input,int rate,int channels,int encoding) throws IOException {
        if(channels<1) channels=1;
        final int bytesPerSample;
        switch (encoding) {
            case 2: bytesPerSample=2; break;       // PCM_16BIT
            case 3: bytesPerSample=1; break;       // PCM_8BIT (unsigned)
            case 4: bytesPerSample=4; break;       // PCM_FLOAT
            case 21: bytesPerSample=3; break;      // PCM_24BIT_PACKED
            case 22: bytesPerSample=4; break;      // PCM_32BIT
            default:
                throw new IOException("Unsupported decoder PCM encoding=" + encoding);
        }
        int frameBytes=bytesPerSample*channels;
        if(input.length%frameBytes!=0) {
            throw new IOException("PCM byte count is not frame-aligned: bytes=" + input.length
                    + " frameBytes=" + frameBytes + " encoding=" + encoding);
        }
        int frames=input.length/frameBytes;
        if(frames==0) throw new IOException("Decoded PCM has no complete frames");
        float[] mono=new float[frames];
        ByteBuffer b=ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<frames;i++){
            float sum=0;
            for(int channel=0;channel<channels;channel++){
                float value;
                switch (encoding) {
                    case 2:
                        value=b.getShort()/32768.0f;
                        break;
                    case 3:
                        value=((b.get() & 0xff)-128)/128.0f;
                        break;
                    case 4:
                        value=b.getFloat();
                        break;
                    case 21: {
                        int raw=(b.get() & 0xff) | ((b.get() & 0xff)<<8) | ((b.get() & 0xff)<<16);
                        if((raw & 0x800000)!=0) raw|=0xff000000;
                        value=raw/8388608.0f;
                        break;
                    }
                    case 22:
                        value=b.getInt()/2147483648.0f;
                        break;
                    default:
                        throw new IOException("Unsupported decoder PCM encoding=" + encoding);
                }
                sum+=value;
            }
            mono[i]=sum/channels;
        }
        if(rate<=0) rate=OUTPUT_RATE;
        int outFrames=Math.max(1,(int)Math.round(frames*(double)OUTPUT_RATE/rate));
        ByteBuffer out=ByteBuffer.allocate(outFrames*2).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<outFrames;i++){
            double pos=i*(double)rate/OUTPUT_RATE;
            int left=Math.min(frames-1,(int)pos), right=Math.min(frames-1,left+1);
            float frac=(float)(pos-left);
            float value=mono[left]+(mono[right]-mono[left])*frac;
            int sample=Math.max(-32768,Math.min(32767,Math.round(value*32767f)));
            out.putShort((short)sample);
        }
        return out.array();
    }

    private static void writeWav(File file,byte[] pcm,int rate) throws IOException {
        try(FileOutputStream out=new FileOutputStream(file)){
            int data=pcm.length;
            writeAscii(out,"RIFF"); writeInt(out,36+data); writeAscii(out,"WAVE");
            writeAscii(out,"fmt "); writeInt(out,16); writeShort(out,1); writeShort(out,1);
            writeInt(out,rate); writeInt(out,rate*2); writeShort(out,2); writeShort(out,16);
            writeAscii(out,"data"); writeInt(out,data); out.write(pcm);
        }
    }
    private static void writeAscii(FileOutputStream o,String s)throws IOException{o.write(s.getBytes("US-ASCII"));}
    private static void writeInt(FileOutputStream o,int v)throws IOException{o.write(v);o.write(v>>>8);o.write(v>>>16);o.write(v>>>24);}
    private static void writeShort(FileOutputStream o,int v)throws IOException{o.write(v);o.write(v>>>8);}
}
