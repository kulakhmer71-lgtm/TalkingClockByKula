package com.kula.talkingclock;

import io.github.kdamdev.khmerformat.KhmerDate;
import io.github.kdamdev.khmerformat.utils.LunarDate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Offline Khmer lunar calendar and categorized holiday data. */
public final class KhmerCalendarEngine {
    public static final ZoneId CAMBODIA_ZONE = ZoneId.of("Asia/Phnom_Penh");
    public static final String CATEGORY_NATIONAL = "national";
    public static final String CATEGORY_BUDDHIST = "buddhist";
    public static final String CATEGORY_INTERNATIONAL = "international";

    private KhmerCalendarEngine() {}

    public static DateInfo fromDate(LocalDate date) {
        if (date == null) throw new IllegalArgumentException("date is required");
        LunarDate lunar = KhmerDate.LunarDate(date);
        String lunarDay = lunar.getDayOfMonth();
        int dayNumber = parseKhmerNumber(lunarDay);
        boolean waxing = lunarDay.contains("កើត");
        boolean silDay = (waxing && dayNumber == 15) || (!waxing && dayNumber >= 14) || (dayNumber == 8 && (lunarDay.contains("កើត") || lunarDay.contains("រោច")));
        List<HolidayInfo> holidays = getHolidays(date);
        return new DateInfo(date, lunar.getDayOfWeek(), lunarDay, lunar.getMonth(),
                lunar.getZodiacYear(), lunar.getEra(), lunar.getBeYear(), silDay, holidays);
    }

    public static DateInfo today() {
        return fromDate(LocalDate.now(CAMBODIA_ZONE));
    }

    public static String getSilDayName(String lunarDay) {
        if (lunarDay == null) return "";
        if (lunarDay.contains("៨ កើត") || lunarDay.contains("៨រោច") || lunarDay.contains("៨ រោច")) {
            return "ថ្ងៃសីលតូច";
        }
        if (lunarDay.contains("១៥ កើត") || lunarDay.contains("១៤ រោច")
                || lunarDay.contains("១៥ រោច")) {
            return "ថ្ងៃសីលធំ";
        }
        return "";
    }

    private static int parseKhmerNumber(String value) {
        if (value == null) return -1;
        StringBuilder ascii = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\u17E0' && c <= '\u17E9') ascii.append((char) ('0' + c - '\u17E0'));
            else if (c >= '0' && c <= '9') ascii.append(c);
            else if (ascii.length() > 0) break;
        }
        try { return Integer.parseInt(ascii.toString()); }
        catch (NumberFormatException ignored) { return -1; }
    }

    public static List<HolidayInfo> getHolidays(LocalDate date) {
        if (date == null) return Collections.emptyList();
        List<HolidayInfo> result = new ArrayList<>();
        addCambodianNationalHolidays(date, result);
        addBuddhistHolidays(date, result);
        addInternationalObservances(date, result);
        return Collections.unmodifiableList(result);
    }

    private static void add(List<HolidayInfo> out, String category, String khmer, String english) {
        out.add(new HolidayInfo(category, khmer, english));
    }

    private static void addCambodianNationalHolidays(LocalDate d, List<HolidayInfo> out) {
        int y=d.getYear(), m=d.getMonthValue(), day=d.getDayOfMonth();
        if (y == 2026) {
            if (m==1&&day==1) add(out,CATEGORY_NATIONAL,"ទិវាចូលឆ្នាំសកល","International New Year's Day");
            if (m==1&&day==7) add(out,CATEGORY_NATIONAL,"ទិវាជ័យជម្នះលើរបបប្រល័យពូជសាសន៍","Victory over Genocide Day");
            if (m==3&&day==8) add(out,CATEGORY_NATIONAL,"ទិវានារីអន្តរជាតិ","International Women's Day");
            if (m==4&&day>=14&&day<=16) add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យចូលឆ្នាំថ្មីប្រពៃណីជាតិ","Khmer New Year");
            if (m==5&&day==1) { add(out,CATEGORY_NATIONAL,"ទិវាពលកម្មអន្តរជាតិ","International Labour Day"); add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យវិសាខបូជា","Visak Bochea"); }
            if (m==5&&day==5) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីច្រត់ព្រះនង្គ័ល","Royal Ploughing Ceremony");
            if (m==5&&day==14) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មព្រះមហាក្សត្រ","King's Birthday");
            if (m==6&&day==18) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មសម្ដេចព្រះមហាក្សត្រី","Queen Mother's Birthday");
            if (m==9&&day==24) add(out,CATEGORY_NATIONAL,"ទិវាប្រកាសរដ្ឋធម្មនុញ្ញ","Constitution Day");
            if (m==10&&day>=10&&day<=12) add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យភ្ជុំបិណ្ឌ","Pchum Ben Festival");
            if (m==10&&day==15) add(out,CATEGORY_NATIONAL,"ទិវាគោរពព្រះវិញ្ញាណក្ខន្ធព្រះបរមរតនកោដ្ឋ","Commemoration Day of King-Father");
            if (m==10&&day==29) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីគ្រងព្រះបរមរាជសម្បត្តិ","King's Coronation Day");
            if (m==11&&day==9) add(out,CATEGORY_NATIONAL,"ទិវាបុណ្យឯករាជ្យជាតិ","Independence Day");
            if (m==11&&day>=23&&day<=25) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យអុំទូក","Water Festival");
            if (m==12&&day==29) add(out,CATEGORY_NATIONAL,"ទិវាសន្តិភាពនៅកម្ពុជា","Cambodia Peace Day");
        } else if (y == 2027) {
            if (m==1&&day==1) add(out,CATEGORY_NATIONAL,"ទិវាចូលឆ្នាំសកល","International New Year's Day");
            if (m==1&&day==7) add(out,CATEGORY_NATIONAL,"ទិវាជ័យជម្នះលើរបបប្រល័យពូជសាសន៍","Victory over Genocide Day");
            if (m==3&&day==8) add(out,CATEGORY_NATIONAL,"ទិវានារីអន្តរជាតិ","International Women's Day");
            if (m==4&&day>=14&&day<=16) add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យចូលឆ្នាំថ្មីប្រពៃណីជាតិ","Khmer New Year");
            if (m==5&&day==1) add(out,CATEGORY_NATIONAL,"ទិវាពលកម្មអន្តរជាតិ","International Labour Day");
            if (m==5&&day==14) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មព្រះមហាក្សត្រ","King's Birthday");
            if (m==5&&day==20) add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យវិសាខបូជា","Visak Bochea");
            if (m==5&&day==24) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីច្រត់ព្រះនង្គ័ល","Royal Ploughing Ceremony");
            if (m==6&&day==18) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មសម្ដេចព្រះមហាក្សត្រី","Queen Mother's Birthday");
            if (m==9&&day==24) add(out,CATEGORY_NATIONAL,"ទិវាប្រកាសរដ្ឋធម្មនុញ្ញ","Constitution Day");
            if ((m==9&&day==29)||(m==9&&day==30)||(m==10&&day==1)) add(out,CATEGORY_NATIONAL,"ពិធីបុណ្យភ្ជុំបិណ្ឌ","Pchum Ben Festival");
            if (m==10&&day==15) add(out,CATEGORY_NATIONAL,"ទិវាគោរពព្រះវិញ្ញាណក្ខន្ធព្រះបរមរតនកោដ្ឋ","Commemoration Day of King-Father");
            if (m==10&&day==29) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីគ្រងព្រះបរមរាជសម្បត្តិ","King's Coronation Day");
            if (m==11&&day==9) add(out,CATEGORY_NATIONAL,"ទិវាបុណ្យឯករាជ្យជាតិ","Independence Day");
            if (m==11&&day>=12&&day<=14) add(out,CATEGORY_NATIONAL,"ព្រះរាជពិធីបុណ្យអុំទូក","Water Festival");
            if (m==12&&day==29) add(out,CATEGORY_NATIONAL,"ទិវាសន្តិភាពនៅកម្ពុជា","Cambodia Peace Day");
        }
    }

    private static void addBuddhistHolidays(LocalDate d, List<HolidayInfo> out) {
        int y=d.getYear(), m=d.getMonthValue(), day=d.getDayOfMonth();
        if (y==2026) {
            if (m==2&&day==2) add(out,CATEGORY_BUDDHIST,"បុណ្យមាឃបូជា","Meak Bochea");
            if (m==5&&day==1) add(out,CATEGORY_BUDDHIST,"បុណ្យវិសាខបូជា","Visak Bochea");
            if (m==7&&day==29) add(out,CATEGORY_BUDDHIST,"បុណ្យអាសាឡ្ហបូជា","Asalha Puja");
            if (m==7&&day==30) add(out,CATEGORY_BUDDHIST,"ចូលព្រះវស្សា","Beginning of Buddhist Lent");
            if (m==9&&day>=28&&m==9) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ","Kan Ben observance");
            if (m==10&&day>=1&&day<=12) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ និងភ្ជុំបិណ្ឌ","Kan Ben and Pchum Ben");
            if (m==10&&day==26) add(out,CATEGORY_BUDDHIST,"ចេញព្រះវស្សា","End of Buddhist Lent");
            if (m==10&&day>=27) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
            if (m==11&&day<=24) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
        } else if (y==2027) {
            if (m==2&&day==21) add(out,CATEGORY_BUDDHIST,"បុណ្យមាឃបូជា","Meak Bochea");
            if (m==5&&day==20) add(out,CATEGORY_BUDDHIST,"បុណ្យវិសាខបូជា","Visak Bochea");
            if (m==7&&day==18) add(out,CATEGORY_BUDDHIST,"បុណ្យអាសាឡ្ហបូជា","Asalha Puja");
            if (m==7&&day==19) add(out,CATEGORY_BUDDHIST,"ចូលព្រះវស្សា","Beginning of Buddhist Lent");
            if (m==9&&day>=16&&day<=30) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ និងភ្ជុំបិណ្ឌ","Kan Ben and Pchum Ben");
            if (m==10&&day==15) add(out,CATEGORY_BUDDHIST,"ចេញព្រះវស្សា","End of Buddhist Lent");
            if ((m==10&&day>=16)||(m==11&&day<=13)) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
        } else if (y==2028) {
            if (m==2&&day==10) add(out,CATEGORY_BUDDHIST,"បុណ្យមាឃបូជា","Meak Bochea");
            if (m==5&&day==8) add(out,CATEGORY_BUDDHIST,"បុណ្យវិសាខបូជា","Visak Bochea");
            if (m==7&&day==6) add(out,CATEGORY_BUDDHIST,"បុណ្យអាសាឡ្ហបូជា","Asalha Puja");
            if (m==7&&day==7) add(out,CATEGORY_BUDDHIST,"ចូលព្រះវស្សា","Beginning of Buddhist Lent");
            if (m==9&&day>=17&&day<=19) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ និងភ្ជុំបិណ្ឌ","Kan Ben and Pchum Ben");
            if (m==10&&day==3) add(out,CATEGORY_BUDDHIST,"ចេញព្រះវស្សា","End of Buddhist Lent");
            if ((m==10&&day>=4)||(m==11&&day<=1)) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
        } else if (y==2029) {
            if (m==1&&day==29) add(out,CATEGORY_BUDDHIST,"បុណ្យមាឃបូជា","Meak Bochea");
            if (m==4&&day==27) add(out,CATEGORY_BUDDHIST,"បុណ្យវិសាខបូជា","Visak Bochea");
            if (m==7&&day==25) add(out,CATEGORY_BUDDHIST,"បុណ្យអាសាឡ្ហបូជា","Asalha Puja");
            if (m==7&&day==26) add(out,CATEGORY_BUDDHIST,"ចូលព្រះវស្សា","Beginning of Buddhist Lent");
            if (m==10&&day>=6&&day<=8) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ និងភ្ជុំបិណ្ឌ","Kan Ben and Pchum Ben");
            if (m==10&&day==22) add(out,CATEGORY_BUDDHIST,"ចេញព្រះវស្សា","End of Buddhist Lent");
            if ((m==10&&day>=23)||(m==11&&day<=20)) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
        } else if (y==2030) {
            if (m==2&&day==17) add(out,CATEGORY_BUDDHIST,"បុណ្យមាឃបូជា","Meak Bochea");
            if (m==5&&day==16) add(out,CATEGORY_BUDDHIST,"បុណ្យវិសាខបូជា","Visak Bochea");
            if (m==7&&day==15) add(out,CATEGORY_BUDDHIST,"បុណ្យអាសាឡ្ហបូជា","Asalha Puja");
            if (m==7&&day==16) add(out,CATEGORY_BUDDHIST,"ចូលព្រះវស្សា","Beginning of Buddhist Lent");
            if (m==9&&day>=25&&day<=27) add(out,CATEGORY_BUDDHIST,"បុណ្យកាន់បិណ្ឌ និងភ្ជុំបិណ្ឌ","Kan Ben and Pchum Ben");
            if (m==10&&day==12) add(out,CATEGORY_BUDDHIST,"ចេញព្រះវស្សា","End of Buddhist Lent");
            if ((m==10&&day>=13)||(m==11&&day<=10)) add(out,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន","Kathina Season");
        }
    }

    private static void addInternationalObservances(LocalDate d, List<HolidayInfo> out) {
        int m=d.getMonthValue(), day=d.getDayOfMonth(), y=d.getYear();
        if (m==1&&day==1) add(out,CATEGORY_INTERNATIONAL,"ចូលឆ្នាំសកល","New Year's Day");
        if (m==1&&day==4) add(out,CATEGORY_INTERNATIONAL,"ទិវាអក្សរស្ទាបពិភពលោក","World Braille Day");
        if (m==2&&day==14) add(out,CATEGORY_INTERNATIONAL,"ទិវានៃក្តីស្រឡាញ់","Valentine's Day");
        if (m==2&&day==21) add(out,CATEGORY_INTERNATIONAL,"ទិវាភាសាមាតុភាសាអន្តរជាតិ","International Mother Language Day");
        if ((y==2026&&m==2&&day==17)||(y==2027&&m==2&&day==6)
                ||(y==2028&&m==1&&day==26)||(y==2029&&m==2&&day==13)||(y==2030&&m==2&&day==3))
            add(out,CATEGORY_INTERNATIONAL,"បុណ្យចូលឆ្នាំចិន","Chinese Lunar New Year");
        if (m==3&&day==20) add(out,CATEGORY_INTERNATIONAL,"ទិវាសុភមង្គលអន្តរជាតិ","International Day of Happiness");
        if (m==3&&day==21) add(out,CATEGORY_INTERNATIONAL,"ទិវាអ្នកមានជម្ងឺ Down ពិភពលោក","World Down Syndrome Day");
        if (m==3&&day==22) add(out,CATEGORY_INTERNATIONAL,"ទិវាទឹកពិភពលោក","World Water Day");
        if (m==4&&day==2) add(out,CATEGORY_INTERNATIONAL,"ទិវាយល់ដឹងអំពីអូទីស្សឹមពិភពលោក","World Autism Awareness Day");
        if (m==4&&day==7) add(out,CATEGORY_INTERNATIONAL,"ទិវាសុខភាពពិភពលោក","World Health Day");
        if (m==4&&day==22) add(out,CATEGORY_INTERNATIONAL,"ទិវាផែនដី","Earth Day");
        if (m==4&&day==23) add(out,CATEGORY_INTERNATIONAL,"ទិវាសៀវភៅ និងសិទ្ធិអ្នកនិពន្ធពិភពលោក","World Book and Copyright Day");
        if (m==5&&day==1) add(out,CATEGORY_INTERNATIONAL,"ទិវាពលកម្មអន្តរជាតិ","International Labour Day");
        if (m==6&&day==5) add(out,CATEGORY_INTERNATIONAL,"ទិវាបរិស្ថានពិភពលោក","World Environment Day");
        if (m==6&&day==20) add(out,CATEGORY_INTERNATIONAL,"ទិវាជនភៀសខ្លួនពិភពលោក","World Refugee Day");
        if (m==6&&day==8) add(out,CATEGORY_INTERNATIONAL,"ទិវាមហាសមុទ្រពិភពលោក","World Oceans Day");
        if (m==6&&day==21) add(out,CATEGORY_INTERNATIONAL,"ទិវាយោគៈអន្តរជាតិ","International Yoga Day");
        if (m==7&&day==30) add(out,CATEGORY_INTERNATIONAL,"ទិវាមិត្តភាពអន្តរជាតិ","International Friendship Day");
        if (m==8&&day==12) add(out,CATEGORY_INTERNATIONAL,"ទិវាយុវជនអន្តរជាតិ","International Youth Day");
        if (m==9&&day==21) add(out,CATEGORY_INTERNATIONAL,"ទិវាសន្តិភាពអន្តរជាតិ","International Day of Peace");
        if (m==9&&day==23) add(out,CATEGORY_INTERNATIONAL,"ទិវាភាសាសញ្ញាអន្តរជាតិ","International Day of Sign Languages");
        if (m==9&&day==27) add(out,CATEGORY_INTERNATIONAL,"ទិវាទេសចរណ៍ពិភពលោក","World Tourism Day");
        if (m==10&&day==1) add(out,CATEGORY_INTERNATIONAL,"ទិវាមនុស្សចាស់អន្តរជាតិ","International Day of Older Persons");
        if (m==10&&day==5) add(out,CATEGORY_INTERNATIONAL,"ទិវាគ្រូបង្រៀនពិភពលោក","World Teachers' Day");
        if (m==10&&day==31) add(out,CATEGORY_INTERNATIONAL,"បុណ្យហាឡូវីន","Halloween");
        if (m==11&&day==20) add(out,CATEGORY_INTERNATIONAL,"ទិវាកុមារពិភពលោក","World Children's Day");
        if (m==12&&day==1) add(out,CATEGORY_INTERNATIONAL,"ទិវាអេដស៍ពិភពលោក","World AIDS Day");
        if (m==12&&day==3) add(out,CATEGORY_INTERNATIONAL,"ទិវាអន្តរជាតិនៃជនមានពិការភាព","International Day of Persons with Disabilities");
        if (m==12&&day==5) add(out,CATEGORY_INTERNATIONAL,"ទិវាអ្នកស្ម័គ្រចិត្តអន្តរជាតិ","International Volunteer Day");
        if (m==12&&day==9) add(out,CATEGORY_INTERNATIONAL,"ទិវាប្រឆាំងអំពើពុករលួយអន្តរជាតិ","International Anti-Corruption Day");
        if (m==12&&day==10) add(out,CATEGORY_INTERNATIONAL,"ទិវាសិទ្ធិមនុស្ស","Human Rights Day");
        if (m==12&&day==24) add(out,CATEGORY_INTERNATIONAL,"បុណ្យណូអែលអែវ","Christmas Eve");
        if (m==12&&day==25) add(out,CATEGORY_INTERNATIONAL,"បុណ្យណូអែល","Christmas Day");
        if (m==12&&day==31) add(out,CATEGORY_INTERNATIONAL,"ថ្ងៃឆ្លងឆ្នាំសកល","New Year's Eve");
    }

    public static String getOfficialHoliday(LocalDate date) {
        StringBuilder result=new StringBuilder();
        for (HolidayInfo h:getHolidays(date)) if (CATEGORY_NATIONAL.equals(h.category)) {
            if (result.length()>0) result.append(" / ");
            result.append(h.khmerName);
        }
        return result.toString();
    }

    public static boolean passesReferenceChecks() {
        DateInfo d2026=fromDate(LocalDate.of(2026,12,24));
        DateInfo d2024=fromDate(LocalDate.of(2024,4,13));
        DateInfo d2027=fromDate(LocalDate.of(2027,9,29));
        DateInfo d2027Kathina=fromDate(LocalDate.of(2027,10,20));
        return "១៥ កើត".equals(d2026.lunarDay) && "មិគសិរ".equals(d2026.lunarMonth)
                && "មមី".equals(d2026.zodiacYear) && "អដ្ឋស័ក".equals(d2026.sakEra)
                && "២៥៧០".equals(d2026.buddhistEra)
                && "៥ កើត".equals(d2024.lunarDay) && "ចេត្រ".equals(d2024.lunarMonth)
                && "រោង".equals(d2024.zodiacYear) && "២៥៦៧".equals(d2024.buddhistEra)
                && hasHoliday(d2027,CATEGORY_NATIONAL,"ពិធីបុណ្យភ្ជុំបិណ្ឌ")
                && hasHoliday(d2027Kathina,CATEGORY_BUDDHIST,"រដូវបុណ្យកឋិន")
                && hasHoliday(fromDate(LocalDate.of(2027,2,14)),CATEGORY_INTERNATIONAL,"ទិវានៃក្តីស្រឡាញ់");
    }

    private static boolean hasHoliday(DateInfo info,String category,String name) {
        for (HolidayInfo h:info.holidays) if (category.equals(h.category)&&name.equals(h.khmerName)) return true;
        return false;
    }

    public static final class HolidayInfo {
        public final String category;
        public final String khmerName;
        public final String englishName;
        private HolidayInfo(String category,String khmerName,String englishName) {
            this.category=category; this.khmerName=khmerName; this.englishName=englishName;
        }
    }

    public static final class DateInfo {
        public final LocalDate gregorianDate;
        public final String weekday,lunarDay,lunarMonth,zodiacYear,sakEra,buddhistEra;
        public final boolean silDay;
        public final List<HolidayInfo> holidays;
        public final String officialHoliday;

        private DateInfo(LocalDate date,String weekday,String lunarDay,String lunarMonth,
                String zodiacYear,String sakEra,String buddhistEra,boolean silDay,List<HolidayInfo> holidays) {
            this.gregorianDate=date; this.weekday=weekday; this.lunarDay=lunarDay;
            this.lunarMonth=lunarMonth; this.zodiacYear=zodiacYear; this.sakEra=sakEra;
            this.buddhistEra=buddhistEra; this.silDay=silDay; this.holidays=holidays;
            StringBuilder names=new StringBuilder();
            for(HolidayInfo h:holidays) {
                if(names.length()>0) names.append(" / ");
                names.append(h.khmerName);
            }
            this.officialHoliday=names.toString();
        }

        public String toKhmerText() {
            StringBuilder text=new StringBuilder();
            text.append("ថ្ងៃ").append(weekday).append(" ").append(lunarDay)
                    .append(" ខែ").append(lunarMonth).append(" ឆ្នាំ").append(zodiacYear)
                    .append(" ").append(sakEra).append(" ព.ស.").append(buddhistEra);
            if(silDay) text.append(" ថ្ងៃសីល");
            if(!officialHoliday.isEmpty()) text.append(" ").append(officialHoliday);
            return text.toString();
        }
    }
}
