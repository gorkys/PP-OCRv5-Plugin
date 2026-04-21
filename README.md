# PP-OCRv5 Auto.js Pro Plugin

这是一个面向 Auto.js Pro 的离线 OCR 插件工程，插件包名为 `com.gorkys.ppocrv5`。当前实现基于 `ONNX Runtime Android`，内置 PP-OCRv5 检测、方向分类、文字识别整套模型，并向脚本侧提供可直接调用的 JavaScript API。

## 1. 当前状态

- 已实现标准 Auto.js Pro 插件注册与加载
- 已内置一套可直接使用的默认模型资源
- 已支持 `det + cls + rec` 三段式 OCR 推理
- 已支持 Auto.js `Image`、`Bitmap` 输入
- 已支持整图识别、区域裁剪、缩放、方向分类
- 已支持 Rhino / Node.js 两套胶水层
- 已验证本地 `assembleDebug` 和 `assembleRelease` 可成功构建

## 2. 插件加载方式

脚本侧统一使用新的插件包名：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
```

## 3. 默认模型说明

结论：默认模式不是单个模型，而是一整套 OCR 模型资源包。

默认资源位于：

```text
app/src/main/assets/ppocrv5/models/default/
  v5_det.onnx
  v5_rec.onnx
  v5_cls.onnx
  ppocrv5_dict.txt
```

它们分别对应：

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
  - 识别字典

## 4. 现在怎么初始化

结论：默认使用时，不需要再手写 `init()`。

最简单用法：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = new OCR();

requestScreenCapture();
sleep(1000);

let img = captureScreen();
let result = ocr.detect(img, {
  maxSideLen: 960,
  boxScoreThresh: 0.6,
  boxThresh: 0.3,
  unClipRatio: 1.5,
  doCls: true
});

log(JSON.stringify(result, null, 2));
ocr.release();
```

也支持工厂方式：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = OCR.create();
```

加载插件后，也支持全局快捷入口：

```javascript
$plugins.load("com.gorkys.ppocrv5");
let ocr = $ocr.createPPocrV5();
```

## 5. 自定义模型目录

如果要切换到设备上的自定义模型目录，也不必直接写 `init()`，推荐这样用：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = OCR.create({
  models: "/sdcard/ppocrv5",
  labelsFile: "ppocrv5_dict.txt"
});
```

自定义模型目录默认文件名约定：

- `v5_det.onnx`
- `v5_rec.onnx`
- `v5_cls.onnx`
- `ppocrv5_dict.txt`

说明：

- `models: "default"`
  - 使用插件内置模型
- `models: "/sdcard/ppocrv5"`
  - 使用设备上的自定义绝对路径模型目录

## 6. 为什么默认不需要 `init()`

结论：我已经把默认引擎初始化改成了懒加载。

现在的行为是：

1. `new OCR()` 时不会立刻加载模型
2. 第一次调用 `detect()` 时，自动初始化默认模型
3. 如果本次 `detect()` 里 `doCls: false`，则先只加载 `det + rec`
4. 只有第一次真正需要方向分类时，才会补载 `cls`

这样做的收益是：

- 默认调用更简洁
- 启动阶段更轻
- 在很多“文字本来就是正向”的场景里，首次识别更快、内存占用更低

## 7. 默认模型会不会影响速度

结论：会影响初始化时延和内存，但现在已经做了按需优化。

当前优化策略：

- `det` 和 `rec`
  - OCR 主流程必需，首次识别时加载
- `cls`
  - 只有在 `doCls: true` 时才会加载

实际建议：

- 如果你识别的内容大多是正常方向的屏幕文字，建议显式传：

```javascript
doCls: false
```

这样通常会更快。

进一步优化建议：

- 尽量传 `region`
  - 只识别目标区域
- 根据场景降低 `maxSideLen`
  - 减少检测输入尺寸
- 复用同一个 `ocr` 实例
  - 避免反复释放和重建

## 8. detect 返回结果

`detect()` / `ocr()` 返回数组，每个元素结构如下：

```javascript
{
  text: "识别出的文本",
  confidence: 0.97,
  detScore: 0.88,
  angle: -2.4,
  region: [left, top, right, bottom],
  center: [cx, cy],
  box: [
    [x1, y1],
    [x2, y2],
    [x3, y3],
    [x4, y4]
  ]
}
```

字段说明：

- `text`
  - 最终识别文本
- `confidence`
  - 识别置信度
- `detScore`
  - 检测框得分
- `angle`
  - 方向分类或矫正后的角度信息
- `region`
  - 外接矩形 `[left, top, right, bottom]`
- `center`
  - 文本框中心点 `[cx, cy]`
- `box`
  - 四点坐标

## 9. detect 参数

支持的主要参数如下：

- `region`
  - `[left, top, right, bottom]`
  - 只识别指定区域
- `scaleUp`
  - 是否先对 ROI 放大 2 倍
- `maxSideLen`
  - 检测前最长边限制
- `padding`
  - 对 `region` 额外扩边像素
- `boxScoreThresh`
  - 检测框平均得分阈值
- `boxThresh`
  - 二值化阈值
- `unClipRatio`
  - DB 框扩张比例
- `doCls`
  - 是否启用方向分类
- `mostCls`
  - 启用多数方向分类策略
  - 仅抽样部分文本框做 `cls`，在方向一致性足够高时将结果应用到整张图
  - 一致性不足时自动回退到全量 `cls`

## 10. 与 Auto.js Pro 内置 OCR 的关系

结论：本插件不是官方 `$ocr` 模块的替身，调用入口要分开。

- 官方 `$ocr.create()`
  - 仍然指向 Auto.js Pro 官方 OCR 插件
- 本项目插件
  - 通过 `$plugins.load("com.gorkys.ppocrv5")` 加载
  - 或通过 `$ocr.createPPocrV5()` 创建

所以，脚本里不要直接把官方 `$ocr.create()` 当成这个插件来用。

## 11. 打包为独立 App 时怎么用

结论：可以直接用，推荐在 Auto.js Pro 打包时把插件一并勾选进 APK。

打包后的脚本仍建议保持：

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = new OCR();
```

不要指望打包后的 App 自动改走官方 `$ocr.create()`。

## 12. 构建与签名

这是一个标准 Android 插件工程，可直接用 Android Studio 打开构建。

当前仓库已验证：

- 本地 `assembleDebug` 成功
- 本地 `assembleRelease` 成功
- `release` APK 已完成正式签名

现有产物：

- `PP-OCRv5-plugin-release.apk`
- `PP-OCRv5-plugin-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/apk/debug/app-debug.apk`

签名说明：

- `debug` 包仅用于测试
- `release` 包已使用项目本地正式签名
- 签名材料位于本地 `.signing/`
- 后续升级必须继续沿用同一套 keystore

## 13. 服务端导出 ONNX 模型

如果后续需要重新导出 PP-OCRv5 官方模型，可使用：

- `tools/server/convert_ppocrv5.sh`

最常用命令：

```bash
chmod +x convert_ppocrv5.sh
./convert_ppocrv5.sh /opt/ppocrv5-export
```

脚本会自动：

- 创建并复用 `/opt/ppocrv5-export/.venv`
- 下载官方 det / rec / cls 推理模型
- 下载 `ppocrv5_dict.txt`
- 输出本项目使用的四个文件

结果文件位于：

```text
/opt/ppocrv5-export/output/
  v5_det.onnx
  v5_rec.onnx
  v5_cls.onnx
  ppocrv5_dict.txt
```

适合 1Panel / Docker 的几点经验：

- Python 必须是 `3.9` 到 `3.13`
- 如果已有独立 Python，可用 `USE_VENV=0`
- 如果只缺少 `packaging` 之类的小依赖，可用 `SKIP_PIP_INSTALL=1` 和 `.pydeps` 模式
- 输出目录必须挂载到宿主机，否则容器里转换成功但宿主机看不到文件

完整说明见：

- `tools/server/README.md`

## 14. 参考资料

- PaddleOCR OCR pipeline docs
  - https://www.paddleocr.ai/latest/en/version3.x/pipeline_usage/OCR.html
- PaddleOCR on-device deployment docs
  - https://www.paddleocr.ai/latest/en/version3.x/deployment/on_device_deployment.html
- PaddleOCR ONNX docs
  - https://www.paddleocr.ai/latest/en/version3.x/deployment/obtaining_onnx_models.html
- Auto.js Pro 插件文档
  - https://www.autojs.cc/docs/v8/plugins.html
- Auto.js Pro 插件开发流程
  - https://www.daowuya.love/autojspro%E6%8F%92%E4%BB%B6%E5%BC%80%E5%8F%91%E6%B5%81%E7%A8%8B/
