package com.kula.talkingclock;

import java.time.LocalDate;

public final class KhmerCalendarEngineSelfTest {
    private KhmerCalendarEngineSelfTest() {}

    public static void main(String[] args) {
        if (!KhmerCalendarEngine.passesReferenceChecks()) {
            throw new AssertionError("Khmer lunar calendar or categorized holiday reference checks failed.");
        }

        assertCategory(LocalDate.of(2027, 1, 7), KhmerCalendarEngine.CATEGORY_NATIONAL, "ទិវាជ័យជម្នះលើរបបប្រល័យពូជសាសន៍");
        assertCategory(LocalDate.of(2027, 2, 21), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យមាឃបូជា");
        assertCategory(LocalDate.of(2027, 5, 20), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យវិសាខបូជា");
        assertCategory(LocalDate.of(2027, 7, 19), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចូលព្រះវស្សា");
        assertCategory(LocalDate.of(2027, 9, 30), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យកាន់បិណ្ឌ");
        assertCategory(LocalDate.of(2027, 10, 20), KhmerCalendarEngine.CATEGORY_BUDDHIST, "រដូវបុណ្យកឋិន");
        assertCategory(LocalDate.of(2027, 2, 6), KhmerCalendarEngine.CATEGORY_INTERNATIONAL, "បុណ្យចូលឆ្នាំចិន");
        assertCategory(LocalDate.of(2027, 12, 25), KhmerCalendarEngine.CATEGORY_INTERNATIONAL, "បុណ្យណូអែល");
        assertCategory(LocalDate.of(2026, 12, 3), KhmerCalendarEngine.CATEGORY_INTERNATIONAL, "ទិវាអន្តរជាតិនៃជនមានពិការភាព");
        assertCategory(LocalDate.of(2028, 2, 10), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យមាឃបូជា");
        assertCategory(LocalDate.of(2028, 5, 8), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យវិសាខបូជា");
        assertCategory(LocalDate.of(2029, 1, 29), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យមាឃបូជា");
        assertCategory(LocalDate.of(2029, 4, 27), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យវិសាខបូជា");
        assertCategory(LocalDate.of(2030, 2, 17), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យមាឃបូជា");
        assertCategory(LocalDate.of(2030, 5, 16), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យវិសាខបូជា");
        assertCategory(LocalDate.of(2028, 7, 7), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចូលព្រះវស្សា");
        assertCategory(LocalDate.of(2028, 10, 3), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចេញព្រះវស្សា");
        assertCategory(LocalDate.of(2028, 9, 18), KhmerCalendarEngine.CATEGORY_BUDDHIST, "បុណ្យភ្ជុំបិណ្ឌ");
        assertCategory(LocalDate.of(2029, 7, 26), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចូលព្រះវស្សា");
        assertCategory(LocalDate.of(2029, 10, 22), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចេញព្រះវស្សា");
        assertCategory(LocalDate.of(2030, 7, 16), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចូលព្រះវស្សា");
        assertCategory(LocalDate.of(2030, 10, 12), KhmerCalendarEngine.CATEGORY_BUDDHIST, "ចេញព្រះវស្សា");
        if (!"ថ្ងៃសីលតូច".equals(KhmerCalendarEngine.getSilDayName("៨ កើត"))) throw new AssertionError("Small Sil label failed.");
        if (!"ថ្ងៃសីលតូច".equals(KhmerCalendarEngine.getSilDayName("៨ រោច"))) throw new AssertionError("Small Sil waning label failed.");
        if (!"ថ្ងៃសីលធំ".equals(KhmerCalendarEngine.getSilDayName("១៥ កើត"))) throw new AssertionError("Full-moon Sil label failed.");
        if (!"ថ្ងៃសីលធំ".equals(KhmerCalendarEngine.getSilDayName("១៤ រោច"))) throw new AssertionError("Last waning Sil label failed.");

        assertLunar(LocalDate.of(2028, 2, 10), "១៥ កើត", "មាឃ");
        assertLunar(LocalDate.of(2028, 5, 8), "១៥ កើត", "ពិសាខ");
        assertLunar(LocalDate.of(2029, 1, 29), "១៥ កើត", "មាឃ");
        assertLunar(LocalDate.of(2029, 4, 27), "១៥ កើត", "ពិសាខ");
        assertLunar(LocalDate.of(2030, 2, 17), "១៥ កើត", "មាឃ");
        assertLunar(LocalDate.of(2030, 5, 16), "១៥ កើត", "ពិសាខ");

        KhmerCalendarEngine.DateInfo today = KhmerCalendarEngine.fromDate(LocalDate.of(2026, 12, 24));
        if (!today.silDay) throw new AssertionError("2026-12-24 must be detected as a Sil day.");
        System.out.println("Khmer calendar and holiday category checks passed: " + today.toKhmerText());
    }

    private static void assertLunar(LocalDate date, String expectedDay, String expectedMonth) {
        KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(date);
        if (!expectedDay.equals(info.lunarDay) || !expectedMonth.equals(info.lunarMonth)) {
            throw new AssertionError("Unexpected Khmer lunar date on " + date + ": "
                    + info.lunarDay + " " + info.lunarMonth);
        }
    }

    private static void assertCategory(LocalDate date, String category, String name) {
        for (KhmerCalendarEngine.HolidayInfo holiday : KhmerCalendarEngine.getHolidays(date)) {
            if (category.equals(holiday.category) && name.equals(holiday.khmerName)) return;
        }
        throw new AssertionError("Missing " + category + " holiday " + name + " on " + date);
    }
}
