# 阿福体重桥 · AFU Weight Bridge

从蚂蚁阿福体脂秤 B1（openScale 识别名 `AFU-BH-TZ-B1`）导入已有测量数据，写入 Android 健康互联（Health Connect）；也可以把最新一条体重复制到剪贴板并打开小米运动健康，供手动保存。

不能自动写入小米运动健康。小米对第三方公开的 [HealthKit 权限](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2330) 只列体重读取，没有体重或体脂写入。国际版 Mi Fitness [应用说明](https://play.google.com/store/apps/details?id=com.xiaomi.wearable)描述的是向 Health Connect 同步，并不承诺读入第三方写入的体重。这不是小米或蚂蚁的官方应用。

## 下载与使用

1. 在 Android 14 或更新手机上下载 [APK](downloads/afu-weight-bridge-v0.1.0.apk)。如手机没有 Health Connect 服务，仍可使用复制到小米的功能。
2. 用 [openScale v3.1.4](https://github.com/oliexdev/openScale/releases/tag/v3.1.4) 或含 B1 支持的更新版连接 B1，选自己的用户，导出 CSV。[型号支持清单](https://github.com/oliexdev/openScale/wiki/Supported-scales-in-openScale) · [B1 驱动](https://github.com/oliexdev/openScale/blob/v3.1.4/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/AfuB1Handler.kt)。本应用不直接配对秤，不访问阿福账号和云历史；已经存在于阿福报告、但不在本地导出中的测量，可以手动录入单条。
3. 在阿福体重桥选择导出时区和 `WEIGHT` 的原单位（kg 或 lb）。CSV 不带单位。不要导入英石（st）或混合单位的数据；先确认或转换整份文件。核对预览后，选择写入安卓健康互联并授权。
4. 要手动录入小米，点“复制最新体重，打开小米运动健康”。在小米的体重页找“手动添加”，入口随应用版本而变。此操作不会替你保存。小米官方另有 [Zepp Life 历史数据导入](https://www.mi.com/uk/support/article/KA-42608/)，仅适合已有该来源的数据，不是任意 CSV 入口，也不是持续同步。

## 数据说明

- 导入真实报告的体脂时，请自行录入阿福显示的百分比。B1 通过 openScale 读出的体脂率是 openScale 根据阻抗等数据计算的估算，不能当作阿福报告值；只在确认 CSV 体脂单位是百分比时才会解析，且默认不会写入。
- 保留 CSV 测量时间和时区。精确重复项合并；同一时刻冲突值会拒绝导入。重复提交到 Health Connect 使用相同客户端记录 ID；若更正旧数值，请先在 Health Connect 删除同一记录再重导。这不会覆盖其他应用写入的记录。
- 不同步阻抗、肌肉、水分等字段。无网络权限、不收集健康数据、不自动读取手机其他文件。请不要把真实 CSV 上传到 GitHub Issues。

## 开发和验证

运行 `./test.sh` 检查 CSV 解析。运行 `./build.sh` 构建 APK，需 JDK 17+、Android SDK Platform 35、Build Tools 35、zip 和本地签名密钥。构建脚本开头列了签名文件与 Android SDK 环境变量；不要提交密钥与密码。预览 APK 以项目测试密钥签名，换密钥的版本需要先卸载旧版。

已运行本地 CSV 测试，并使用 Android SDK 构建、核验 APK 签名和清单。没有在你的安卓手机/B1 上实测蓝牙、健康权限弹窗或小米页面，不声称完成端到端自动同步。

参考：[Android 健康互联入门](https://developer.android.com/health-and-fitness/health-connect/get-started) · [openScale 导出格式源代码](https://github.com/oliexdev/openScale/blob/880e7ee7f1fc22e2a27fa3af6c91186ea8f83e84/android_app/app/src/main/java/com/health/openscale/core/usecase/ImportExportUseCases.kt#L156-L245) · [小米国行隐私政策](https://watch.xiaomiwear.com/html/privacy/index.html?locale=zh_cn&model=app&type=sport_healthy_privacy)
