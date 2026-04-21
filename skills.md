# PP-OCRv5 项目协作技能说明

这个文件用于给后续接手本项目的人或代理快速建立上下文。

## 1. 项目目标

- 项目类型：Auto.js Pro 插件 APK
- 插件包名：`com.gorkys.ppocrv5`
- 目标：在 Auto.js Pro 中提供本地离线 OCR 能力
- 当前后端：`ONNX Runtime Android`

## 2. 默认模型事实

- 当前只内置一套默认模型资源
- 默认资源是完整的 `det + cls + rec + labels`
- 资源位于：
  - `app/src/main/assets/ppocrv5/models/default/v5_det.onnx`
  - `app/src/main/assets/ppocrv5/models/default/v5_rec.onnx`
  - `app/src/main/assets/ppocrv5/models/default/v5_cls.onnx`
  - `app/src/main/assets/ppocrv5/models/default/ppocrv5_dict.txt`

## 3. 模型含义

- `v5_det.onnx`
  - 文本检测
  - 来源：`PP-OCRv5_mobile_det`
- `v5_rec.onnx`
  - 文本识别
  - 来源：`PP-OCRv5_mobile_rec`
- `v5_cls.onnx`
  - 文本方向分类
  - 来源：`PP-LCNet_x0_25_textline_ori`
- `ppocrv5_dict.txt`
  - 识别标签字典

## 4. 正确调用方式

默认用法不再需要显式 `init()`：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = new OCR();
```

也支持：

```javascript
$plugins.load("com.gorkys.ppocrv5");
let ocr = $ocr.createPPocrV5();
```

自定义模型目录推荐：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = OCR.create({
  models: "/sdcard/ppocrv5",
  labelsFile: "ppocrv5_dict.txt"
});
```

## 5. 初始化策略

- `new OCR()` 时不会立即加载默认模型
- 首次 `detect()` 时自动初始化
- 如果本次 `detect()` 的 `doCls` 为 `false`
  - 先只加载 `det + rec`
- 首次需要方向分类时
  - 再补载 `cls`

这套策略是本项目当前的性能优化核心。

## 6. 调用入口边界

- Auto.js Pro 官方 `$ocr.create()` 仍然是官方 OCR 插件
- 本项目不要依赖官方 `$ocr.create()`
- 项目脚本统一使用：
  - `$plugins.load("com.gorkys.ppocrv5")`

## 7. 打包 App 的注意事项

- 打包 Auto.js Pro 独立 App 时，推荐把插件一起勾选进 APK
- 不建议让最终用户再单独安装插件 APK
- 即使打包进 APK，脚本调用仍建议保持：
  - `$plugins.load("com.gorkys.ppocrv5")`

## 8. 构建环境事实

- Android Gradle Plugin：`4.1.0`
- 兼容 Gradle：`6.5`
- JDK：`11`
- 本机 JDK 路径：
  - `.tools/jdk11/jdk-11.0.30+7`
- Android SDK 路径来自：
  - `local.properties`

本项目构建时使用这些环境变量：

- `JAVA_HOME`
- `GRADLE_USER_HOME`
- `HOME`
- `USERPROFILE`
- `ANDROID_SDK_HOME`

## 9. 正式签名策略

- 项目已支持从：
  - `.signing/release-signing.properties`
  读取发布签名配置
- `.signing/` 已加入 `.gitignore`
- 当前正式包已使用该签名构建成功

后续接手时必须注意：

- 不要丢失 keystore
- 不要更换 alias / 密码
- 否则后续正式版本无法覆盖升级

## 10. 服务端模型导出经验

服务端脚本：

- `tools/server/convert_ppocrv5.sh`

已踩过的坑：

- Python `3.14` 不支持 Paddle wheel
- `packaging` 可能缺失
- 容器里转换成功但宿主机目录为空，通常是挂载路径配错
- 1Panel 容器中适合把输出目录单独挂载成持久卷

推荐容器内输出目录：

- `/opt/ppocrv5-export`

## 11. 关键代码位置

- 模型解析：
  - `app/src/main/java/com/gorkys/ppocrv5/ModelLocator.java`
- OCR 配置：
  - `app/src/main/java/com/gorkys/ppocrv5/OcrConfig.java`
- 推理主流程：
  - `app/src/main/java/com/gorkys/ppocrv5/OnnxOcrEngine.java`
- 插件实例与懒加载初始化：
  - `app/src/main/java/com/gorkys/ppocrv5/PpOcrV5Plugin.java`
- Rhino 胶水层：
  - `app/src/main/assets/ppocrv5/index-rhino.js`
- Node.js 胶水层：
  - `app/src/main/assets/ppocrv5/index-nodejs.js`

## 12. 交付前检查清单

- 默认调用无需 `init()` 即可识别
- `doCls: false` 时首次不会加载 `cls`
- README 与实际行为一致
- release keystore 已备份
- release APK 已重新构建
