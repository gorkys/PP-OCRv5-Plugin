## 版本说明

这是 `PP-OCRv5 Auto.js Pro Plugin` 的 `1.2.0` 版本。

## 主要变更

- 优化默认模型加载流程
  - 默认模型优先走缓存路径加载
  - 缓存目录不可用时自动回退到内存模型加载
- 优化引擎初始化策略
  - 首次 `doCls: false` 时仅加载 `det + rec`
  - 后续需要方向分类时再懒加载 `cls`
- 优化推理内存与批处理
  - `det / cls / rec` 改为复用 direct `FloatBuffer`
  - `cls / rec` 支持批量推理
  - `rec` 按文本框宽度动态分批
  - `rec` 在满足条件时启用双 session 并行识别
- 增加阶段耗时日志
  - `PP-OCRv5` 日志中可查看 `det / cls / rec` 分段耗时
  - 并行识别场景下新增 `recWall` 与 `recRunSum` 指标

## 使用建议

```javascript
let OCR = $plugins.load("com.gorkys.ppocrv5");
let ocr = new OCR();
let result = ocr.detect(captureScreen(), {
  doCls: true,
  mostCls: false
});
```

如果业务场景中的截图基本都是正常方向文本，建议显式传：

```javascript
doCls: false
```

## 验证边界

- 本版本已完成本地 `assembleDebug` 与 `assembleRelease` 构建验证
- 已在真实设备上完成多轮性能回归，热路径较 `1.1.0` 有改善
- 当前仓库没有自动化识别率回归集，因此本版本未提供“识别率无下降”的自动化证明

## 附件

- `app/build/outputs/apk/release/app-release.apk`
