package ai.onnxruntime.providers;

import java.util.EnumSet;
import java.util.Iterator;

/* JADX INFO: loaded from: classes.dex */
public interface OrtFlags {
    int getValue();

    /* JADX INFO: renamed from: ai.onnxruntime.providers.OrtFlags$-CC, reason: invalid class name */
    public final /* synthetic */ class CC {
        public static <E extends Enum<E> & OrtFlags> int aggregateToInt(EnumSet<E> enumSet) {
            Iterator it = enumSet.iterator();
            int value = 0;
            while (it.hasNext()) {
                value |= ((OrtFlags) it.next()).getValue();
            }
            return value;
        }
    }
}
