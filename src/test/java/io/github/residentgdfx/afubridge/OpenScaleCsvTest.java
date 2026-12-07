package io.github.residentgdfx.afubridge;

import java.io.IOException;
import java.io.StringReader;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

/** No Android/JUnit dependencies. All records, dates, and notes are synthetic. */
public final class OpenScaleCsvTest {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final String HEADER = "DATE,TIME,WEIGHT,BODY_FAT";
    private static int checks;
    private static List<Reading> parse(String s, boolean pounds, boolean pct) throws IOException {
        return OpenScaleCsv.parse(new StringReader(s), SHANGHAI, pounds, pct);
    }
    private static void check(boolean yes) {
        if (!yes) throw new AssertionError("CSV test case " + (checks + 1));
        checks++;
    }
    private static void bad(String s, ZoneId zone) throws Exception {
        try {
            OpenScaleCsv.parse(new StringReader(s), zone, false, true);
            throw new AssertionError("Expected an invalid CSV");
        } catch (IOException expected) { check(!expected.getMessage().isEmpty()); }
    }
    public static void main(String[] ignored) throws Exception {
        String valid = "\uFEFFTIME,COMMENT,WEIGHT,Body_Fat,DATE\r\n"
            + "\"08:05:10.125\",\"synthetic, \"\"text\"\"\r\nnew line\",70,18.5,2025-02-03\r\n"
            + "08:06,,70.1,,2025-02-04\r\n08:07,,,,2025-02-05\r\n";
        List<Reading> rows = parse(valid, false, true);
        check(rows.size() == 2);
        check(rows.get(0).time().equals(Instant.parse("2025-02-03T00:05:10.125Z")));
        check(rows.get(0).offset().equals(ZoneOffset.ofHours(8)));
        check(rows.get(0).kg() == 70 && rows.get(0).bodyFat() == 18.5);
        check(rows.get(1).bodyFat() == null);
        String one = HEADER + "\n2025-07-23,09:00,150,22.1";
        check(Math.abs(parse(one, true, true).get(0).kg() - 68.0388555) < 1e-8);
        check(OpenScaleCsv.parse(new StringReader(one), SHANGHAI, true).get(0).bodyFat() == null);
        check(parse(HEADER + "\r2025-07-23,02:00,77,N/A", false, false).get(0).bodyFat() == null);
        check(parse("DATE,TIME,WEIGHT\n2024-02-29,09:15,70", false, true).size() == 1);
        check(parse("DATE,TIME,SOURCE,BODY_FAT,WEIGHT\n2026-01-02,21:05:01.001,synthetic,19.3,62.1", false, true).get(0).kg() == 62.1);
        bad("", SHANGHAI);
        bad("dateTime,weight,fat\n2025-01-02 03:04,70,25", SHANGHAI); // unsupported 2.x schema
        bad("DATE,TIME,WEIGHT,weight\n2025-01-02,08:30,80,75", SHANGHAI);
        bad(HEADER + "\n2025-02-29,08:00,70,20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,24:00,70,20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,NaN,20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,Infinity,20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,101", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,1e99,20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,\"20", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,\"20\"X", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,\"20,3\"", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,21,foo", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,,", SHANGHAI);
        bad(HEADER + "\n2025-01-01,08:00,70,20\n2025-01-01,08:04,0,20", SHANGHAI);
        ZoneId ny = ZoneId.of("America/New_York");
        bad(HEADER + "\n2024-11-03,01:30,70,20", ny); // ambiguous fall-back
        bad(HEADER + "\n2024-03-10,02:15,70,20", ny); // spring-forward missing local time
        bad(HEADER + "\n2025-01-01,08:00," + "1".repeat(32769) + ",20", SHANGHAI);
        System.out.println(checks + " openScale CSV checks passed.");
    }
}
