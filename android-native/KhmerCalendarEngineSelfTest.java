package com.kula.talkingclock;

import java.time.LocalDate;

public final class KhmerCalendarEngineSelfTest {
    private KhmerCalendarEngineSelfTest() {}

    public static void main(String[] args) {
        if (!KhmerCalendarEngine.passesReferenceChecks()) {
            KhmerCalendarEngine.DateInfo currentReference =
                    KhmerCalendarEngine.fromDate(LocalDate.of(2026, 12, 24));
            KhmerCalendarEngine.DateInfo historicalReference =
                    KhmerCalendarEngine.fromDate(LocalDate.of(2024, 4, 13));
            throw new AssertionError(
                    "Khmer lunar calendar reference mismatch. 2026-12-24="
                            + currentReference.toKhmerText()
                            + "; 2024-04-13=" + historicalReference.toKhmerText()
            );
        }
        KhmerCalendarEngine.DateInfo today =
                KhmerCalendarEngine.fromDate(LocalDate.of(2026, 12, 24));
        if (!today.silDay) {
            throw new AssertionError("2026-12-24 must be detected as a Sil day.");
        }
        System.out.println("Khmer calendar reference checks passed: " + today.toKhmerText());
    }
}
