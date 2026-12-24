package com.kula.talkingclock;

import io.github.kdamdev.khmerformat.KhmerDate;
import io.github.kdamdev.khmerformat.utils.LunarDate;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Offline Khmer Chhankitek date adapter.
 * Calculation source: kdamdev/khmerformat-java (MIT); see khmer-calendar-lib/NOTICE.md.
 */
public final class KhmerCalendarEngine {
    public static final ZoneId CAMBODIA_ZONE = ZoneId.of("Asia/Phnom_Penh");

    private KhmerCalendarEngine() {}

    public static DateInfo fromDate(LocalDate date) {
        if (date == null) throw new IllegalArgumentException("date is required");
        LunarDate lunar = KhmerDate.LunarDate(date);
        String lunarDay = lunar.getDayOfMonth();
        int dayNumber = parseKhmerNumber(lunarDay);
        boolean waxing = lunarDay.contains("កើត");
        boolean silDay = dayNumber == 8 || (waxing && dayNumber == 15) || (!waxing && dayNumber == 14);
        return new DateInfo(
                date,
                lunar.getDayOfWeek(),
                lunarDay,
                lunar.getMonth(),
                lunar.getZodiacYear(),
                lunar.getEra(),
                lunar.getBeYear(),
                silDay,
                getOfficialHoliday(date)
        );
    }

    public static DateInfo today() {
        return fromDate(LocalDate.now(CAMBODIA_ZONE));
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
        try {
            return Integer.parseInt(ascii.toString());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Official Cambodian public holidays for 2026, based on the published annual schedule.
     * Other years intentionally return no public-holiday label until their official schedule is added.
     */
    public static String getOfficialHoliday(LocalDate date) {
        if (date.getYear() != 2026) return "";
        int month = date.getMonthValue();
        int day = date.getDayOfMonth();
        if (month == 1 && day == 1) return "ទិវាចូលឆ្នាំសកល";
        if (month == 1 && day == 7) return "ទិវាជ័យជម្នះលើរបបប្រល័យពូជសាសន៍";
        if (month == 3 && day == 8) return "ទិវានារីអន្តរជាតិ";
        if (month == 4 && day >= 14 && day <= 16) return "ពិធីបុណ្យចូលឆ្នាំថ្មីប្រពៃណីជាតិ";
        if (month == 5 && day == 1) return "ទិវាពលកម្មអន្តរជាតិ និងបុណ្យវិសាខបូជា";
        if (month == 5 && day == 5) return "ព្រះរាជពិធីច្រត់ព្រះនង្គ័ល";
        if (month == 5 && day == 14) return "ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មព្រះមហាក្សត្រ";
        if (month == 6 && day == 18) return "ព្រះរាជពិធីបុណ្យចម្រើនព្រះជន្មសម្ដេចព្រះមហាក្សត្រី";
        if (month == 9 && day == 24) return "ទិវាប្រកាសរដ្ឋធម្មនុញ្ញ";
        if (month == 10 && day >= 10 && day <= 12) return "ពិធីបុណ្យភ្ជុំបិណ្ឌ";
        if (month == 10 && day == 15) return "ទិវាប្រារព្ធព្រះរាជពិធីគោរពព្រះវិញ្ញាណក្ខន្ធព្រះបរមរតនកោដ្ឋ";
        if (month == 10 && day == 29) return "ព្រះរាជពិធីគ្រងព្រះបរមរាជសម្បត្តិ";
        if (month == 11 && day == 9) return "ទិវាបុណ្យឯករាជ្យជាតិ";
        if (month == 11 && day >= 23 && day <= 25) return "ព្រះរាជពិធីបុណ្យអុំទូក";
        if (month == 12 && day == 29) return "ទិវាសន្តិភាពនៅកម្ពុជា";
        return "";
    }

    public static boolean passesReferenceChecks() {
        DateInfo d2026 = fromDate(LocalDate.of(2026, 12, 24));
        DateInfo d2024 = fromDate(LocalDate.of(2024, 4, 13));
        return "១៥ កើត".equals(d2026.lunarDay)
                && "មិគសិរ".equals(d2026.lunarMonth)
                && "មមី".equals(d2026.zodiacYear)
                && "អដ្ឋស័ក".equals(d2026.sakEra)
                && "២៥៧០".equals(d2026.buddhistEra)
                && "៥ កើត".equals(d2024.lunarDay)
                && "ចេត្រ".equals(d2024.lunarMonth)
                && "រោង".equals(d2024.zodiacYear)
                && "២៥៦៧".equals(d2024.buddhistEra);
    }

    public static final class DateInfo {
        public final LocalDate gregorianDate;
        public final String weekday;
        public final String lunarDay;
        public final String lunarMonth;
        public final String zodiacYear;
        public final String sakEra;
        public final String buddhistEra;
        public final boolean silDay;
        public final String officialHoliday;

        private DateInfo(LocalDate gregorianDate, String weekday, String lunarDay,
                         String lunarMonth, String zodiacYear, String sakEra,
                         String buddhistEra, boolean silDay, String officialHoliday) {
            this.gregorianDate = gregorianDate;
            this.weekday = weekday;
            this.lunarDay = lunarDay;
            this.lunarMonth = lunarMonth;
            this.zodiacYear = zodiacYear;
            this.sakEra = sakEra;
            this.buddhistEra = buddhistEra;
            this.silDay = silDay;
            this.officialHoliday = officialHoliday;
        }

        public String toKhmerText() {
            StringBuilder text = new StringBuilder();
            text.append("ថ្ងៃ").append(weekday).append(" ").append(lunarDay)
                    .append(" ខែ").append(lunarMonth)
                    .append(" ឆ្នាំ").append(zodiacYear).append(" ")
                    .append(sakEra).append(" ព.ស.").append(buddhistEra);
            if (silDay) text.append(" ថ្ងៃសីល");
            if (!officialHoliday.isEmpty()) text.append(" ").append(officialHoliday);
            return text.toString();
        }
    }
}
