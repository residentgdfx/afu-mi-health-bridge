package io.github.residentgdfx.afubridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.graphics.Insets;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.datatypes.BodyFatRecord;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.WeightRecord;
import android.health.connect.datatypes.units.Mass;
import android.health.connect.datatypes.units.Percentage;
import android.net.Uri;
import android.os.Bundle;
import android.os.OutcomeReceiver;
import android.os.PersistableBundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class MainActivity extends Activity {
    private static final int PICK = 11, PERMIT = 12;
    private static final String WRITE_WEIGHT = "android.permission.health.WRITE_WEIGHT";
    private static final String WRITE_FAT = "android.permission.health.WRITE_BODY_FAT";
    private static final String[] MI_APPS = {"com.mi.health", "com.xiaomi.wearable"};
    private final DecimalFormat numbers = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private final DateTimeFormatter when = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss XXX");
    private List<Reading> staged = List.of();
    private TextView preview, status;
    private EditText timezone;
    private Spinner weightUnits;
    private CheckBox csvFatPercent, exportFat;
    private Button write, manual;
    private boolean writing, fromOpenScale;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p * 2);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(p + safe.left, p + safe.top, p + safe.right, p * 2 + safe.bottom);
            return insets;
        });
        scroll.addView(root, new ViewGroup.LayoutParams(-1, -2));
        addText(root, "阿福体重桥", 27);
        addText(root, "蚂蚁阿福 B1 · openScale CSV → Android 健康互联", 16);
        addText(root, "小米运动健康未公开体重写入接口；下面的“写入”只写 Android 健康互联，不会显示为已同步小米。", 15);
        addText(root, "CSV 的导出时区（默认手机时区）", 15);
        timezone = new EditText(this);
        timezone.setSingleLine(true);
        timezone.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        timezone.setText(ZoneId.systemDefault().getId());
        root.addView(timezone);
        weightUnits = new Spinner(this);
        ArrayAdapter<String> units = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"选择 CSV 中的 WEIGHT 单位", "公斤（kg）", "磅（lb）"});
        units.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        weightUnits.setAdapter(units);
        root.addView(weightUnits);
        csvFatPercent = new CheckBox(this);
        csvFatPercent.setText("我确认 CSV 的 BODY_FAT 用的是百分比（%）");
        root.addView(csvFatPercent);
        button(root, "选择 openScale 导出的 CSV", this::chooseCsv);
        button(root, "打开 openScale", () -> openPackages("未找到 openScale。请按项目说明安装支持 B1 的版本。", "com.health.openscale", "com.health.openscale.oss", "com.health.openscale.beta", "com.health.openscale.debug"));
        button(root, "从阿福报告录入一条（当前时间）", this::manualEntry);
        preview = addText(root, "", 16);
        exportFat = new CheckBox(this);
        exportFat.setText("同时导出体脂率（可选）");
        root.addView(exportFat);
        write = button(root, "写入 Android 健康互联", this::confirmWrite);
        manual = button(root, "复制最新体重，打开小米运动健康", this::goMi);
        status = addText(root, "还没有选择数据。", 15);
        button(root, "数据使用说明", () -> startActivity(new Intent(this, PrivacyActivity.class)));
        refresh();
        setContentView(scroll);
    }

    private TextView addText(LinearLayout root, String text, int size) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setPadding(0, 6, 0, 8);
        root.addView(v);
        return v;
    }

    private Button button(LinearLayout root, String label, Runnable action) {
        Button v = new Button(this);
        v.setText(label); v.setAllCaps(false); v.setOnClickListener(view -> action.run());
        root.addView(v);
        return v;
    }

    private void chooseCsv() {
        if (writing) return;
        if (weightUnits.getSelectedItemPosition() == 0) {
            status.setText("请先确认 openScale 导出时使用的单位。英石（st）请先换为 kg 后再导入。");
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, PICK);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        final ZoneId zone;
        try { zone = ZoneId.of(timezone.getText().toString().trim()); }
        catch (RuntimeException e) { status.setText("时区不合法，例如 Asia/Shanghai。请修正后重新选文件。"); return; }
        Uri uri = data.getData();
        boolean lb = weightUnits.getSelectedItemPosition() == 2;
        boolean fatIsPercent = csvFatPercent.isChecked();
        writing = true; refresh(); status.setText("正在读取本地文件…");
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalArgumentException("无法打开所选文件");
                List<Reading> parsed = OpenScaleCsv.parse(new InputStreamReader(input, StandardCharsets.UTF_8), zone, lb, fatIsPercent);
                List<Reading> cleaned = normalize(parsed);
                if (cleaned.isEmpty()) throw new IllegalArgumentException("没有可用的体重记录");
                runOnUiThread(() -> stage(cleaned, true, "已读取 " + cleaned.size() + " 条。核对这些记录都属于你；不要导入家人的记录。"));
            } catch (Exception e) {
                runOnUiThread(() -> stage(List.of(), false,
                        "CSV 未导入：" + (e.getMessage() == null ? "无法读取文件" : e.getMessage())));
            }
        }, "local-csv-reader").start();
    }

    private static List<Reading> normalize(List<Reading> parsed) {
        TreeMap<Instant, Reading> unique = new TreeMap<>();
        for (Reading row : parsed) {
            Reading existing = unique.putIfAbsent(row.time(), row);
            if (existing != null && !existing.equals(row)) {
                throw new IllegalArgumentException("同一时间有不同测量值。请检查是否混入了其他人的记录。");
            }
        }
        return List.copyOf(unique.values());
    }

    private void stage(List<Reading> rows, boolean csv, String message) {
        writing = false;
        staged = rows.stream().sorted(Comparator.comparing(Reading::time)).collect(Collectors.toList());
        fromOpenScale = csv;
        exportFat.setChecked(false);
        status.setText(message);
        refresh();
    }

    private void refresh() {
        boolean empty = staged.isEmpty();
        boolean hasFat = staged.stream().anyMatch(r -> r.bodyFat() != null);
        write.setEnabled(!empty && !writing);
        manual.setEnabled(!empty && !writing);
        exportFat.setEnabled(hasFat && !writing);
        exportFat.setText(fromOpenScale ? "同时导出 openScale 估算体脂率（默认不写）" : "同时导出录入的体脂率（默认不写）");
        preview.setText(empty ? "预览：无记录" : "预览：" + staged.size() + " 条\n"
                + "最早 " + describe(staged.get(0)) + "\n最新 " + describe(staged.get(staged.size() - 1)));
    }

    private String describe(Reading r) {
        return r.time().atOffset(r.offset()).format(when) + " · " + numbers.format(r.kg()) + " kg"
                + (r.bodyFat() == null ? "" : " · " + numbers.format(r.bodyFat()) + "%");
    }

    private void manualEntry() {
        if (writing) return;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(24 * getResources().getDisplayMetrics().density);
        form.setPadding(p, 0, p, 0);
        EditText kg = new EditText(this), fat = new EditText(this);
        kg.setHint("体重（kg，必填）"); fat.setHint("体脂率（%，选填）");
        kg.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        fat.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(kg); form.addView(fat);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("录入当前测量")
                .setMessage("只输入报告里的值。保存会替换当前预览，使用手机当前时间，不会直接写入。")
                .setView(form).setNegativeButton("取消", null).setPositiveButton("预览", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            try {
                Instant now = Instant.now();
                String body = fat.getText().toString().trim();
                Reading row = new Reading(now, ZoneId.systemDefault().getRules().getOffset(now),
                        Double.parseDouble(kg.getText().toString().trim()), body.isEmpty() ? null : Double.parseDouble(body));
                dialog.dismiss();
                stage(List.of(row), false, "已录入，尚未写入。");
            } catch (RuntimeException ex) { kg.setError("请输入有效的体重与体脂率"); }
        }));
        dialog.show();
    }

    private void confirmWrite() {
        if (staged.isEmpty() || writing) return;
        long fatCount = exportFat.isChecked() ? staged.stream().filter(r -> r.bodyFat() != null).count() : 0;
        new AlertDialog.Builder(this).setTitle("写入 Android 健康互联？")
                .setMessage("将提交 " + staged.size() + " 条体重" + (fatCount > 0 ? "及 " + fatCount + " 条体脂率" : "")
                        + "。请先核对来源与时间。这不是写入小米运动健康。")
                .setNegativeButton("取消", null).setPositiveButton("确认", (d,i) -> startWrite()).show();
    }

    private void startWrite() {
        if (staged.isEmpty() || writing) return;
        boolean fat = exportFat.isChecked() && staged.stream().anyMatch(r -> r.bodyFat() != null);
        List<String> missing = new ArrayList<>();
        if (checkSelfPermission(WRITE_WEIGHT) != PackageManager.PERMISSION_GRANTED) missing.add(WRITE_WEIGHT);
        if (fat && checkSelfPermission(WRITE_FAT) != PackageManager.PERMISSION_GRANTED) missing.add(WRITE_FAT);
        try {
            HealthConnectManager hc = getSystemService(HealthConnectManager.class);
            if (hc == null) { status.setText("此系统未提供 Android 健康互联，不能自动写入。仍可复制体重。"); return; }
            if (!missing.isEmpty()) { requestPermissions(missing.toArray(String[]::new), PERMIT); return; }
            List<Record> records = new ArrayList<>();
            for (Reading r : staged) {
                records.add(new WeightRecord.Builder(metadata(r, "weight"), r.time(), Mass.fromGrams(r.kg() * 1000)).setZoneOffset(r.offset()).build());
                if (fat && r.bodyFat() != null)
                    records.add(new BodyFatRecord.Builder(metadata(r, "fat"), r.time(), Percentage.fromValue(r.bodyFat())).setZoneOffset(r.offset()).build());
            }
            writing = true; refresh();
            insert(hc, records, 0);
        } catch (LinkageError | RuntimeException ex) {
            writing = false; refresh();
            status.setText("当前系统的 Android 健康互联无法写入。请检查系统更新与健康互联权限。");
        }
    }

    private Metadata metadata(Reading row, String type) {
        return new Metadata.Builder()
                .setClientRecordId("afubridge:" + type + ":" + row.time())
                .setClientRecordVersion(1L).build();
    }

    private void insert(HealthConnectManager hc, List<Record> records, int start) {
        if (start >= records.size()) {
            writing = false; refresh();
            status.setText("Android 健康互联已接受 " + records.size() + " 项写入请求（重导不会新建相同时间与类型的记录）。未验证小米端接收。");
            return;
        }
        int end = Math.min(start + 100, records.size());
        status.setText("提交 Android 健康互联：" + start + " / " + records.size());
        try {
            hc.insertRecords(records.subList(start, end), getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
                @Override public void onResult(InsertRecordsResponse result) { insert(hc, records, end); }
                @Override public void onError(HealthConnectException error) {
                    failInsert(start, "系统错误代码 " + error.getErrorCode());
                }
            });
        } catch (RuntimeException error) { failInsert(start, "系统服务或权限不可用"); }
    }

    private void failInsert(int submitted, String reason) {
        writing = false; refresh();
        status.setText("写入中止：" + reason + "。停止前系统已接受 " + submitted + " 项；小米端未验证。");
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code != PERMIT) return;
        if (grants.length == 0) { status.setText("没有授予健康写入权限。"); return; }
        for (int grant : grants) if (grant != PackageManager.PERMISSION_GRANTED) {
            status.setText("没有授予所需权限，未提交。可不选体脂率后重试，或复制体重。"); return;
        }
        startWrite();
    }

    private void goMi() {
        if (staged.isEmpty()) return;
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData item = ClipData.newPlainText("体重（kg）", numbers.format(staged.get(staged.size() - 1).kg()));
        PersistableBundle sensitive = new PersistableBundle();
        sensitive.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        item.getDescription().setExtras(sensitive);
        clipboard.setPrimaryClip(item);
        status.setText("已复制最新一条的体重（kg）；如果你的小米版本有手动添加入口，请自行核对时间并保存。");
        openPackages("体重已复制，但未找到小米运动健康。", MI_APPS);
    }

    private void openPackages(String error, String... packages) {
        for (String app : packages) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(app);
            if (intent != null) { startActivity(intent); return; }
        }
        status.setText(error);
    }
}
