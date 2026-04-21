package ai.onnxruntime;

import java.util.Iterator;
import java.util.Map;

/* JADX INFO: loaded from: classes.dex */
public interface OnnxValue extends AutoCloseable {
    @Override // java.lang.AutoCloseable
    void close();

    ValueInfo getInfo();

    OnnxValueType getType();

    Object getValue() throws OrtException;

    public enum OnnxValueType {
        ONNX_TYPE_UNKNOWN(0),
        ONNX_TYPE_TENSOR(1),
        ONNX_TYPE_SEQUENCE(2),
        ONNX_TYPE_MAP(3),
        ONNX_TYPE_OPAQUE(4),
        ONNX_TYPE_SPARSETENSOR(5),
        ONNX_TYPE_OPTIONAL(6);

        public final int value;

        OnnxValueType(int i) {
            this.value = i;
        }
    }

    /* JADX INFO: renamed from: ai.onnxruntime.OnnxValue$-CC, reason: invalid class name */
    public final /* synthetic */ class CC {
        public static void close(Iterable<? extends OnnxValue> iterable) {
            Iterator<? extends OnnxValue> it = iterable.iterator();
            while (it.hasNext()) {
                it.next().close();
            }
        }

        public static void close(Map<String, ? extends OnnxValue> map) {
            Iterator<? extends OnnxValue> it = map.values().iterator();
            while (it.hasNext()) {
                it.next().close();
            }
        }
    }
}
