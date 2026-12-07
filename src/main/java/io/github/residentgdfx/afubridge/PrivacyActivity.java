package io.github.residentgdfx.afubridge;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

public final class PrivacyActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        TextView body = new TextView(this);
        int p = Math.round(24 * getResources().getDisplayMetrics().density);
        body.setPadding(p, p * 2, p, p);
        body.setTextSize(17);
        body.setText("阿福体重桥 · 数据使用说明\n\n"
                + "应用没有互联网权限，不读取你的 Health Connect 历史，不需要登录。"
                + "只会读取你选择的本地 CSV，或使用你亲手录入的数值。预览仅在内存中。\n\n"
                + "只有你点击写入，并授予 Android 健康互联（Health Connect）相应权限时，"
                + "应用才会把选中的体重，以及你明确勾选提交的体脂率，写入系统健康数据库。"
                + "可以在 Android 设置中撤销权限或删除本应用创建的记录。\n\n"
                + "你主动点击复制时，只有体重数字会进入系统剪贴板；字符串标为敏感。"
                + "系统或第三方应用的隐私设置由各自管理。\n\n"
                + "这里的写入不代表小米运动健康已经接收。");
        scroll.addView(body);
        setContentView(scroll);
    }
}
