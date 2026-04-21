#!/usr/bin/env bash
set -euo pipefail

WORK_DIR="${1:-$PWD/.ppocrv5-export}"
PYTHON_BIN="${PYTHON_BIN:-python3}"
PADDLE_VERSION="${PADDLE_VERSION:-3.3.1}"
P2O_VERSION="${P2O_VERSION:-2.1.0}"
USE_VENV="${USE_VENV:-1}"
SKIP_PIP_INSTALL="${SKIP_PIP_INSTALL:-0}"
PY_DEPS_DIR="${PY_DEPS_DIR:-$WORK_DIR/.pydeps}"
VENV_CREATED="${VENV_CREATED:-0}"

DOWNLOAD_DIR="$WORK_DIR/downloads"
MODEL_DIR="$WORK_DIR/models"
OUTPUT_DIR="$WORK_DIR/output"
VENV_DIR="$WORK_DIR/.venv"

mkdir -p "$DOWNLOAD_DIR" "$MODEL_DIR" "$OUTPUT_DIR"

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Missing required command: $1" >&2
    exit 1
  fi
}

download() {
  local url="$1"
  local out="$2"
  if [ -f "$out" ]; then
    echo "Using existing file: $out"
    return
  fi
  if command -v curl >/dev/null 2>&1; then
    curl -fL "$url" -o "$out"
    return
  fi
  if command -v wget >/dev/null 2>&1; then
    wget -O "$out" "$url"
    return
  fi
  echo "curl or wget is required for downloads" >&2
  exit 1
}

extract_model() {
  local tar_file="$1"
  local target_dir="$2"
  if [ -d "$target_dir" ]; then
    echo "Using existing directory: $target_dir"
    return
  fi
  tar -xf "$tar_file" -C "$MODEL_DIR"
}

convert_model() {
  local model_dir="$1"
  local save_file="$2"
  "$PYTHON_BIN" -m paddle2onnx.command \
    --model_dir "$model_dir" \
    --model_filename inference.json \
    --params_filename inference.pdiparams \
    --save_file "$save_file" \
    --opset_version 13 \
    --enable_auto_update_opset True \
    --enable_onnx_checker True \
    --optimize_tool None
}

require_cmd "$PYTHON_BIN"
require_cmd tar

if [ -d "$PY_DEPS_DIR" ]; then
  export PYTHONPATH="$PY_DEPS_DIR${PYTHONPATH:+:$PYTHONPATH}"
fi

PY_VERSION="$("$PYTHON_BIN" - <<'PY'
import sys
print(f"{sys.version_info.major}.{sys.version_info.minor}")
PY
)"

case "$PY_VERSION" in
  3.9|3.10|3.11|3.12|3.13)
    ;;
  *)
    echo "Unsupported Python version: $PY_VERSION" >&2
    echo "PaddlePaddle pip wheels require Python 3.9-3.13 on Linux x86_64." >&2
    exit 1
    ;;
esac

if [ "$USE_VENV" = "1" ]; then
  if [ ! -x "$VENV_DIR/bin/python" ]; then
    "$PYTHON_BIN" -m venv "$VENV_DIR"
    VENV_CREATED="1"
  else
    echo "Using existing virtual environment: $VENV_DIR"
  fi
  # shellcheck disable=SC1091
  source "$VENV_DIR/bin/activate"
  PYTHON_BIN="python"
fi

ensure_module() {
  local module_name="$1"
  local package_name="$2"
  if "$PYTHON_BIN" - <<PY >/dev/null 2>&1
import importlib.util
import sys
sys.exit(0 if importlib.util.find_spec("${module_name}") else 1)
PY
  then
    return
  fi

  if [ "$USE_VENV" = "1" ]; then
    "$PYTHON_BIN" -m pip install "$package_name"
    return
  fi

  mkdir -p "$PY_DEPS_DIR"
  "$PYTHON_BIN" -m pip install --target "$PY_DEPS_DIR" "$package_name"
  export PYTHONPATH="$PY_DEPS_DIR${PYTHONPATH:+:$PYTHONPATH}"
}

ensure_module "packaging" "packaging"

if [ "$SKIP_PIP_INSTALL" != "1" ]; then
  if [ "$VENV_CREATED" = "1" ]; then
    "$PYTHON_BIN" -m pip install --upgrade pip
  fi
  ensure_module "paddle" "paddlepaddle==$PADDLE_VERSION"
  ensure_module "paddle2onnx" "paddle2onnx==$P2O_VERSION"
fi

download \
  "https://paddle-model-ecology.bj.bcebos.com/paddlex/official_inference_model/paddle3.0.0/PP-OCRv5_mobile_det_infer.tar" \
  "$DOWNLOAD_DIR/PP-OCRv5_mobile_det_infer.tar"
download \
  "https://paddle-model-ecology.bj.bcebos.com/paddlex/official_inference_model/paddle3.0.0/PP-OCRv5_mobile_rec_infer.tar" \
  "$DOWNLOAD_DIR/PP-OCRv5_mobile_rec_infer.tar"
download \
  "https://paddle-model-ecology.bj.bcebos.com/paddlex/official_inference_model/paddle3.0.0/PP-LCNet_x0_25_textline_ori_infer.tar" \
  "$DOWNLOAD_DIR/PP-LCNet_x0_25_textline_ori_infer.tar"
download \
  "https://raw.githubusercontent.com/PaddlePaddle/PaddleOCR/main/ppocr/utils/dict/ppocrv5_dict.txt" \
  "$DOWNLOAD_DIR/ppocrv5_dict.txt"

extract_model "$DOWNLOAD_DIR/PP-OCRv5_mobile_det_infer.tar" "$MODEL_DIR/PP-OCRv5_mobile_det_infer"
extract_model "$DOWNLOAD_DIR/PP-OCRv5_mobile_rec_infer.tar" "$MODEL_DIR/PP-OCRv5_mobile_rec_infer"
extract_model "$DOWNLOAD_DIR/PP-LCNet_x0_25_textline_ori_infer.tar" "$MODEL_DIR/PP-LCNet_x0_25_textline_ori_infer"

convert_model "$MODEL_DIR/PP-OCRv5_mobile_det_infer" "$OUTPUT_DIR/v5_det.onnx"
convert_model "$MODEL_DIR/PP-OCRv5_mobile_rec_infer" "$OUTPUT_DIR/v5_rec.onnx"
convert_model "$MODEL_DIR/PP-LCNet_x0_25_textline_ori_infer" "$OUTPUT_DIR/v5_cls.onnx"
cp "$DOWNLOAD_DIR/ppocrv5_dict.txt" "$OUTPUT_DIR/ppocrv5_dict.txt"

echo
echo "Done. Exported files:"
ls -lh "$OUTPUT_DIR"
