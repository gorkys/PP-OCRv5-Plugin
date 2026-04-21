# PP-OCRv5 服务端转换说明

这个目录用于在 Linux 服务器或容器中把 Paddle 官方推理模型转换为本项目可直接使用的 ONNX 文件。

脚本：

- `convert_ppocrv5.sh`

输出文件：

- `v5_det.onnx`
- `v5_rec.onnx`
- `v5_cls.onnx`
- `ppocrv5_dict.txt`

## 1. 环境要求

- Linux `x86_64`
- Python `3.9` 到 `3.13`
- 可用的 `pip`
- `tar`
- `curl` 或 `wget`

不支持：

- Python `2.x`
- Python `3.14+`
- ARM 服务器未经验证

## 2. 最简单用法

建议把输出目录放在持久化挂载路径下，例如：

```bash
/opt/ppocrv5-export
```

首次执行：

```bash
chmod +x convert_ppocrv5.sh
./convert_ppocrv5.sh /opt/ppocrv5-export
```

默认行为：

- 自动创建工作目录
- 自动创建并复用 `/opt/ppocrv5-export/.venv`
- 自动下载官方 det / rec / cls 模型
- 自动下载 `ppocrv5_dict.txt`
- 自动转换为 ONNX

## 3. 默认目录结构

执行后通常会得到：

```text
/opt/ppocrv5-export/
  .venv/
  downloads/
  models/
  output/
```

其中：

- `.venv/`
  - 持久化 Python 虚拟环境
- `downloads/`
  - 原始下载文件缓存
- `models/`
  - 解压后的 Paddle 推理模型
- `output/`
  - 最终导出的 ONNX 文件

## 4. 复用持久化虚拟环境

如果工作目录已经挂载持久化，后续容器每次启动只需要重复执行：

```bash
./convert_ppocrv5.sh /opt/ppocrv5-export
```

脚本会自动复用已有 `.venv`，不会每次都重下大包。

## 5. 使用已有 Python 运行环境

如果 1Panel 或其他面板已经给你准备好了独立 Python 运行环境，可以不创建虚拟环境：

```bash
USE_VENV=0 PYTHON_BIN=/path/to/python3 ./convert_ppocrv5.sh /opt/ppocrv5-export
```

例如：

```bash
USE_VENV=0 PYTHON_BIN=python3 ./convert_ppocrv5.sh /opt/ppocrv5-export
```

## 6. 只修补缺失的小依赖

如果容器里已经装好了 `paddlepaddle` 和 `paddle2onnx`，只是缺少 `packaging` 这类轻量依赖，可以避免重装大包：

```bash
mkdir -p /opt/ppocrv5-export/.pydeps
python3 -m pip install --target /opt/ppocrv5-export/.pydeps packaging
SKIP_PIP_INSTALL=1 USE_VENV=0 PY_DEPS_DIR=/opt/ppocrv5-export/.pydeps PYTHON_BIN=python3 ./convert_ppocrv5.sh /opt/ppocrv5-export
```

这种模式适合容器临时环境，能尽量减少重复下载。

## 7. 导出完成后的文件

成功后，以下文件会出现在：

```bash
/opt/ppocrv5-export/output/
```

文件列表：

- `v5_det.onnx`
- `v5_rec.onnx`
- `v5_cls.onnx`
- `ppocrv5_dict.txt`

这些文件可以直接复制到本项目：

```text
app/src/main/assets/ppocrv5/models/default/
```

## 8. 可选打包下载

```bash
cd /opt/ppocrv5-export
tar -czf ppocrv5-onnx.tar.gz output
```

然后下载：

```bash
/opt/ppocrv5-export/ppocrv5-onnx.tar.gz
```

## 9. 常见问题

### 9.1 找不到 `paddlepaddle`

通常是 Python 版本不对。优先检查：

```bash
python3 --version
```

必须是 `3.9` 到 `3.13`。

### 9.2 缺少 `packaging`

直接补：

```bash
python3 -m pip install packaging
```

或者按上面的 `.pydeps` 方式只补轻量依赖。

### 9.3 容器里有文件，宿主机目录却是空的

通常是挂载路径填错了。需要分别确认：

- 宿主机目录
- 容器内目标目录
- 脚本实际写入路径

如果脚本写到容器内非挂载目录，转换成功了宿主机也看不到。

### 9.4 以前用过错误路径怎么办

如果容器还在，可以用 `docker cp` 把容器里的输出救出来，再改正确挂载路径重新跑。
