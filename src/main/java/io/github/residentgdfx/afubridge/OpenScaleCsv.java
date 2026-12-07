package io.github.residentgdfx.afubridge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Reads current openScale CSV exports (DATE, TIME, WEIGHT, optional BODY_FAT).
 * Exported numbers have no unit tags, and times have no UTC offset. No unit,
 * device identity, user identity, offset or body-fat estimate is inferred.
 * Independent file-format adapter; no upstream code is bundled. */
public final class OpenScaleCsv {
    private OpenScaleCsv() {}
    private static final int MAX_CHARS = 4 * 1024 * 1024;
    private static final int MAX_ROWS = 10000;
    private static final int MAX_COLUMNS = 256;
    private static final int MAX_FIELD = 32768;
    private static final double KG_PER_LB = 0.45359237;
    private static final Pattern DECIMAL = Pattern.compile(
        "[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][+-]?[0-9]+)?");

    /** Safe default: a unitless body-fat cell is not assumed to be a percentage. */
    public static List<Reading> parse(Reader input, ZoneId exportZone,
                                       boolean weightInPounds) throws IOException {
        return parse(input, exportZone, weightInPounds, false);
    }

    /** Call only after the user has identified the export's units (kg/lb and,
     * if enabled, %). Rows without a weight cannot represent a weigh-in and are
     * ignored; a malformed non-empty weight row rejects the complete import. */
    public static List<Reading> parse(Reader input, ZoneId exportZone,
                                       boolean weightInPounds, boolean bodyFatIsPercent)
                                       throws IOException {
        Objects.requireNonNull(exportZone, "exportZone");
        Rows csv = new Rows(Objects.requireNonNull(input, "input"));
        List<String> header = csv.next();
        if (header == null) throw new IOException("文件为空，请选择 openScale 导出的 CSV。");
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).trim().toUpperCase(Locale.ROOT);
            if (key.isEmpty() || columns.put(key, i) != null)
                throw new IOException("CSV 表头有空列名或重名列。");
        }
        for (String k : new String[]{"DATE", "TIME", "WEIGHT"}) {
            if (!columns.containsKey(k))
                throw new IOException("缺少 " + k + " 列；请选择 openScale 3.x 导出的 CSV，不要选择照片 ZIP。");
        }
        int d = columns.get("DATE"), t = columns.get("TIME"), w = columns.get("WEIGHT");
        Integer f = bodyFatIsPercent ? columns.get("BODY_FAT") : null;
        List<Reading> out = new ArrayList<>();
        for (List<String> row; (row = csv.next()) != null; ) {
            if (csv.record > MAX_ROWS + 1)
                throw new IOException("CSV 超过 10000 条，请按时间分批导出。");
            if (row.size() == 1 && row.get(0).trim().isEmpty()) continue;
            if (row.size() != header.size()) throw csv.problem("列数和表头不符");
            String weight = row.get(w).trim();
            if (weight.isEmpty()) continue;
            LocalDateTime wall;
            try {
                wall = LocalDateTime.of(
                    LocalDate.parse(row.get(d).trim(), DateTimeFormatter.ISO_LOCAL_DATE),
                    LocalTime.parse(row.get(t).trim(), DateTimeFormatter.ISO_LOCAL_TIME));
            } catch (DateTimeException e) {
                throw csv.problem("日期或时间无效，应为 2026-01-02、08:10 或 08:10:30");
            }
            List<ZoneOffset> offsets = exportZone.getRules().getValidOffsets(wall);
            if (offsets.size() != 1)
                throw csv.problem("该时间在所选时区不存在或有两个可能值；请核对导出时区");
            double kg = number(weight, "体重", csv) * (weightInPounds ? KG_PER_LB : 1.0);
            String fat = f == null ? "" : row.get(f).trim();
            Double pct = fat.isEmpty() ? null : number(fat, "体脂率", csv);
            try {
                ZoneOffset offset = offsets.get(0);
                out.add(new Reading(wall.toInstant(offset), offset, kg, pct));
            } catch (IllegalArgumentException e) {
                throw csv.problem(e.getMessage());
            }
        }
        if (out.isEmpty()) throw new IOException("没有包含体重的记录。");
        return out;
    }

    private static double number(String value, String label, Rows csv) throws IOException {
        if (value.length() > 32 || !DECIMAL.matcher(value).matches())
            throw csv.problem(label + "应为十进制数字，不带单位");
        double n = Double.parseDouble(value);
        if (!Double.isFinite(n)) throw csv.problem(label + "超出范围");
        return n;
    }

    /** Streaming comma CSV with UTF-8 BOM (at Reader boundary), CR/LF/CRLF,
     * doubled quotes and quoted embedded line breaks. Never reads arbitrary files into memory. */
    private static final class Rows {
        final BufferedReader reader;
        int chars, record;
        boolean skipLf;
        Rows(Reader reader) { this.reader = new BufferedReader(reader); }
        IOException problem(String what) {
            return new IOException("CSV 第 " + record + " 条：" + what + "。");
        }
        int get() throws IOException {
            int c = reader.read();
            if (c >= 0 && ++chars > MAX_CHARS) throw new IOException("CSV 文件过大，请分批导出（上限 4M 字符）。");
            return c;
        }
        void add(List<String> row, StringBuilder cell) throws IOException {
            if (row.size() >= MAX_COLUMNS) throw problem("列数过多");
            row.add(cell.toString());
            cell.setLength(0);
        }
        List<String> next() throws IOException {
            int c = get();
            if (record == 0 && c == '\uFEFF') c = get();
            if (skipLf && c == '\n') c = get();
            skipLf = false;
            if (c < 0) return null;
            record++;
            List<String> row = new ArrayList<>();
            StringBuilder cell = new StringBuilder();
            boolean quoted = false, closed = false;
            while (true) {
                if (c < 0) {
                    if (quoted) throw problem("引号没有闭合");
                    add(row, cell);
                    return row;
                }
                if (quoted) {
                    if (c == '"') { quoted = false; closed = true; }
                    else cell.append((char)c);
                } else if (closed && c == '"') {
                    cell.append('"'); quoted = true; closed = false;
                } else if (c == ',') {
                    add(row, cell); closed = false;
                } else if (c == '\r' || c == '\n') {
                    skipLf = c == '\r';
                    add(row, cell);
                    return row;
                } else if (closed || (c == '"' && cell.length() != 0)) {
                    throw problem("引号位置不正确");
                } else if (c == '"') {
                    quoted = true;
                } else {
                    cell.append((char)c);
                }
                if (cell.length() > MAX_FIELD) throw problem("单元格过长");
                c = get();
            }
        }
    }
}
