# Watch Sensor Lab

Galaxy Watch5 Pro / Wear OS 传感器实验室。界面语言为英文，采用暗色卡片、圆角指标、横向页面切换和纵向滚动，适配手表窄屏与圆形显示区域。

## 功能页

| 页面 | 功能 |
|---|---|
| Home | 传感器概览、关键数值和实时趋势摘要 |
| Compass | 地磁场 X/Y/Z、磁场强度（µT）、倾斜补偿罗盘、磁场变化波形 |
| Pressure | 气压（hPa）、气压推算海拔、短时爬升/下降率、压力波形、GPS 海拔对照 |
| Motion | 三轴加速度/陀螺仪/重力、合加速度 g、线性加速度、姿态角、步数和步频、运动波形 |
| Light | 环境照度（lux）、照度变化波形；若其他手表公开相应传感器，也显示湿度、接近距离、环境温度 |
| GPS | GNSS 速度、配速、轨迹距离、方向、经纬度、定位精度、GPS 速度波形 |
| Thermal | 连续皮肤表面温度趋势、一次性接触物温度、环境温度、心率、IBI/RMSSD、SpO₂、PPG 原始波形、ECG 原始波形、BIA 体成分 |
| Sensors | 运行时真实传感器清单：名称、厂商、类型、量程、分辨率和功耗字段 |

所有曲线都由真实传感器回调样本绘制，不填入假数据。硬件或 SDK 未提供的项目会显示空值/不可用状态。

## 硬件覆盖和解释

Watch5 Pro 官方规格列出加速度计、气压计、陀螺仪、地磁传感器、环境光传感器、温度传感器及 BioActive 传感器；定位由 GNSS 提供。标准传感器列表由 Android `SensorManager` 在运行时查询，不以型号表伪造设备可见性。

需要注意：

- Watch5 Pro 没有单独的轮速/速度传感器。应用使用 GNSS 的 `Location.speed`，必要时以连续有效定位点的距离/时间推算速度；步频另行显示。
- 气压高度以 1013.25 hPa 标准大气参考值推算，受天气和当地气压影响；更适合看相对高度变化，绝对高度请同时参考 GNSS。
- 磁场强度是 X/Y/Z 的向量模长；磁铁、钢材、扬声器和充电设备会干扰读数，不是专业金属探测器。
- 温度页支持连续皮肤表面温度趋势，以及一次性接触物温度和手表周围环境温度；不是远距离物温或人体核心体温。Watch5 需运行基于 Android 13 / API 33 或更高版本的手表系统才能使用皮肤温度 tracker。
- Samsung Health Sensor SDK 还提供逐搏间期 IBI；应用可据此计算短窗口 RMSSD 作为探索性波动观察，并非临床 HRV 指标。
- PPG / ECG 展示的是原始信号，不进行心律识别；BIA、血氧、温度和心率数据都属于健康/健身参考，不用于诊断或治疗。公开的 Health Sensor SDK tracker 列表未提供血压测量通道，因此本项目不读取或从 PPG 推算血压。

详细列表见 [`docs/SENSORS.md`](docs/SENSORS.md)。三星专有 SDK 的安装、开发者模式和限制见 [`docs/SAMSUNG_HEALTH_SENSOR_SDK.md`](docs/SAMSUNG_HEALTH_SENSOR_SDK.md)。

## GitHub Actions 构建 APK

1. 解压本项目，将文件夹内容推送到 GitHub 仓库的 `main` 或 `master` 分支。
2. 打开仓库的 **Actions** 页面，选择 **Build Watch Sensor Lab APK**。推送、Pull Request 或手动 `Run workflow` 都会触发构建。
3. 构建成功后，进入该次 workflow run 页面底部的 **Artifacts**，下载 `WatchSensorLab-debug`，其中包含 `app-debug.apk`。
4. 将 APK 安装到 Galaxy Watch。调试版用于开发测试；正式发布前还应设置 release 签名、版本号和隐私政策。

工作流使用 JDK 17、Gradle 8.9、Android Gradle Plugin 8.7.3、Kotlin 2.0.21。会执行 `assembleDebug`、JUnit 单元测试和 Android Lint，并上传 APK 与 lint 报告。

### 可选：让 Actions 同时包含三星专有 SDK

不设置额外配置时，Actions 会构建不含三星 AAR 的标准 APK，其他 Android 传感器功能仍可运行。若要在 Actions APK 中启用温度/PPG/ECG/BIA/Health tracker，请先从三星官方渠道取得 AAR，并按 [`docs/SAMSUNG_HEALTH_SENSOR_SDK.md`](docs/SAMSUNG_HEALTH_SENSOR_SDK.md) 将其保存在你自己的私有 SDK 仓库，再配置两个 GitHub Actions secrets。不要把三星 AAR 放入公开仓库。

## 兼容性

- 目标：Wear OS Powered by Samsung；重点为 Galaxy Watch5 Pro。
- `minSdk = 30`（Android 11），`compileSdk = 35`。
- 其他 Wear OS 手表可使用 Android 公开传感器 API；三星专用 Health Sensor SDK 只在三星支持的 Galaxy Watch 设备和服务版本上工作。
- GPS、步数和健康数据在首次使用时需要相应运行时权限。

## 本地开发

本项目未附 Gradle Wrapper。使用 Android Studio / 本地命令行开发时，安装 Android SDK Platform 35、JDK 17 和 Gradle 8.9，然后在项目根目录执行 `gradle :app:assembleDebug`。没有三星 AAR 时，专用健康传感器桥接仍可编译，但页面会提示缺少 SDK。

## 项目结构

```text
app/src/main/java/com/harryyang19/sensorlab/
  MainActivity.kt
  data/       # SensorManager、GNSS、状态快照和数学函数
  health/     # 可选 Samsung Health Sensor SDK 反射桥
  ui/         # Wear OS 风格多页面 UI、指标卡片、趋势图
app/src/test/ # SensorMath 单元测试
docs/         # 传感器覆盖和 Samsung SDK 接入说明
.github/workflows/ # GitHub Actions APK 构建流程
```
