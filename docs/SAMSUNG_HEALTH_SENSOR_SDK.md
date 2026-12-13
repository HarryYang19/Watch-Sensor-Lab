# Samsung Health Sensor SDK（可选扩展）

项目的 Android `SensorManager` 部分不依赖三星私有库，可直接通过 GitHub Actions 构建。温度、PPG、ECG、BIA、心率和 SpO₂ 等专用通道使用 Samsung Health Sensor SDK；三星没有允许本项目随源码重新分发官方 AAR，因此压缩包内不包含该文件。

## 1. 获取并放置官方 SDK

1. 使用 Samsung Developer 账号登录三星官方 Health Sensor SDK 页面：
   https://developer.samsung.com/health/sensor
2. 下载三星提供的 SDK 包，并查看随附的 API Reference / Programming Guide。
3. 将官方 `samsung-health-sensor-api.aar` 放到项目：

   `app/libs/samsung-health-sensor-api.aar`

4. 本项目的 `app/build.gradle.kts` 会在检测到该文件时自动加入依赖。没有 AAR 时仍能编译，专用通道会显示 SDK missing 状态。

请遵守三星 SDK 附带的许可条款，不要把该 AAR 上传到公开仓库或公开发布包中。

## 2. 在 Galaxy Watch 上进行开发者测试

三星 Health Sensor Service 的 SDK 数据访问受应用包名和签名校验。开发阶段可在手表上开启 Developer mode：

1. 打开手表 Settings。
2. 进入 Apps，再打开 Health Sensor Service（某些系统版本可能显示 Health Platform）。
3. 在 Health Sensor Service 版本标题区域快速点击约 10 次，直到出现 Developer mode。
4. 开启 Developer mode 并接受三星许可提示。
5. 安装通过本项目构建的 APK 后测试。

Developer mode 仅供开发和调试，不是面向普通用户的发布方案。公开分发需要按三星流程提交 partner request，并注册应用包名及 release 签名 SHA-256。没有完成审核/注册时，SDK 可能返回 `SDK_POLICY_ERROR`。

官方说明：
- SDK 介绍与可用 tracker：https://developer.samsung.com/health/sensor/guide/introduction.html
- Developer mode：https://developer.samsung.com/health/sensor/guide/developer-mode.html
- 分发流程：https://developer.samsung.com/health/sensor/process.html
- 权限表：https://developer.samsung.com/health/sensor/guide/permission-request.html

## 3. 本项目调用的专用 tracker

| 功能 | Tracker | 实时/测量数据 |
|---|---|---|
| 连续皮肤温度 | `SKIN_TEMPERATURE_CONTINUOUS` | 连续皮肤表面温度样本，并可读取环境温度字段 |
| 一次性接触温度 | `SKIN_TEMPERATURE_ON_DEMAND` | `OBJECT_TEMPERATURE`、`AMBIENT_TEMPERATURE` |
| 心率 | `HEART_RATE_CONTINUOUS` | BPM、IBI 逐搏间期；本地绘制 IBI 趋势并计算短窗口探索性 RMSSD |
| 血氧 | `SPO2_ON_DEMAND` | SpO₂ 百分比 |
| PPG | `PPG_CONTINUOUS` | PPG Green 原始 ADC 波形（官方文档标注连续采样 25 Hz） |
| ECG | `ECG_ON_DEMAND` | ECG 毫伏原始数据（官方文档标注 500 Hz），显示最近样本窗口 |
| 体成分 | `BIA_ON_DEMAND` | 体脂比例、骨骼肌量、体水分、基础代谢估算 |

每次连接后应用查询 `getSupportHealthTrackerTypes()`，只在该表/固件实际报告支持时启动 tracker。不同机型、Health Sensor Service 版本可能返回不同能力。MF-BIA 与部分新 tracker 仅支持较新的 Galaxy Watch 型号，不假定 Watch5 Pro 一定支持。当前公开 tracker 列表没有血压 tracker，因此本应用不显示血压读数，也不会从 PPG 信号臆测血压。

三星规定 on-demand tracker 应在前台使用、单次不超过约 30 秒，并且同一时间只运行一个 on-demand tracker；进行 on-demand 测量时，连续 tracker 也可能出现无效值。因此本项目会在启动另一种测量前停止当前 BioActive tracker；应用退到后台时也停止所有正在进行的 Health Sensor SDK 测量。连续 HR 和 PPG 需要用户手动停止。

## 4. BIA 的个人资料

BIA 需要身高、体重、年龄和性别来构造 `TrackerUserProfile`。这些字段仅在当前页面的 Compose 内存状态中使用，不写入文件、不上传网络。请只填写实际使用者自己的数据；测量结果仅作一般健康/健身参考。

## 5. 温度测量方式

Watch5 系列及更新机型在满足固件和 Health Sensor Service 要求时可用皮肤温度 tracker。应用提供两种模式：`SKIN_TEMPERATURE_CONTINUOUS` 用于观察佩戴时的皮肤表面温度变化；`SKIN_TEMPERATURE_ON_DEMAND` 用于一次性测量，与手表后盖传感器区域接触的物体温度。SDK 的 `OBJECT_TEMPERATURE` 描述接触物 / 皮肤表面温度，`AMBIENT_TEMPERATURE` 是手表周围环境温度。摘下手表测物体时，需要让后盖传感器区域与物体接触；它不是远距离红外测温仪，也不等同于人体核心体温。Watch5 系列需要更新到基于 Android 13（API 33）或更高版本的手表系统才提供皮肤温度 tracker。应用在退到后台时会停止温度 tracker。

## 6. 心率间期与波形数据解释

- 心率 tracker 的 `IBI_LIST` 是毫秒单位的逐搏间期，`IBI_STATUS_LIST` 中状态为 `0` 的间期才会被采纳。
- 页面中的 RMSSD 取最近不超过 20 个有效间期计算，样本不足时显示空值。由于样本窗口短、腕部光学测量会受动作和接触状态影响，它只用于观察波动，不是临床 HRV、心律筛查或诊断结果。
- PPG Green 波形是原始 ADC 数据；ECG 波形是毫伏数据。应用只显示信号，不分类心律，也不做医疗判断。

## 7. GitHub Actions 接入私有 AAR

基础构建无需任何额外设置。若你希望 Actions 构建出的 APK 也包含三星 SDK，请把官方 AAR 保存在你自己有权访问的**私有**仓库（不要放进公共仓库），并在当前应用仓库添加两个 Actions repository secrets：

- `SAMSUNG_SENSOR_SDK_REPOSITORY`：私有 SDK 仓库，格式为 `owner/repository`；该仓库根目录应包含 `samsung-health-sensor-api.aar`。
- `SAMSUNG_SENSOR_SDK_TOKEN`：对该私有仓库有只读权限的 GitHub token。

工作流会在构建时短暂检出该私有仓库、复制 AAR 到 `app/libs`，构建完成后删除临时副本。若不设置这些 secrets，工作流仍正常构建不含三星专用 SDK 的基础 APK。
