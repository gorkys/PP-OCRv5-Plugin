package org.autojs.plugin.sdk;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.autojs.plugin.sdk.IAutoJsRemoteCall;

/* JADX INFO: loaded from: classes2.dex */
public abstract class PluginService extends Service {
    private final IBinder mPluginBinder = new IAutoJsRemoteCall.Stub() { // from class: org.autojs.plugin.sdk.PluginService.1
        /* JADX WARN: Multi-variable type inference failed */
        @Override // org.autojs.plugin.sdk.IAutoJsRemoteCall
        public Map call(String str, Map map, final IAutoJsRemoteCallback iAutoJsRemoteCallback) throws RemoteException {
            if (str == null) {
                return new Result("action is null").toMap();
            }
            if (map == null) {
                map = Collections.emptyMap();
            }
            try {
                return PluginService.this.onRemoteCall(str, map, iAutoJsRemoteCallback == null ? null : new RemoteCallback() { // from class: org.autojs.plugin.sdk.PluginService.1.1
                    @Override // org.autojs.plugin.sdk.PluginService.RemoteCallback
                    public Result call(String str2, Map<String, Object> map2) throws RemoteException {
                        return Result.fromMap(iAutoJsRemoteCallback.call(str2, map2));
                    }
                }).toMap();
            } catch (Exception e) {
                e.printStackTrace();
                return new Result(PluginService.exceptionToString(e)).toMap();
            }
        }
    };

    public interface RemoteCallback {
        Result call(String str, Map<String, Object> map) throws RemoteException;
    }

    protected abstract Result onRemoteCall(String str, Map<String, Object> map, RemoteCallback remoteCallback) throws RuntimeException;

    protected static class Result {
        private final Map<String, ?> data;
        private final String error;

        public Result(String str) {
            this(str, Collections.emptyMap());
        }

        public Result(String str, Map<String, ?> map) {
            this.error = str == null ? "" : str;
            this.data = map == null ? Collections.emptyMap() : map;
        }

        public Result(Map<String, ?> map) {
            this("", map);
        }

        public String getError() {
            return this.error;
        }

        public Map<String, ?> getData() {
            return this.data;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public Map<String, ?> toMap() {
            HashMap map = new HashMap();
            map.put("error", this.error);
            map.put("data", this.data);
            return map;
        }

        public String toString() {
            return "Result{error='" + this.error + "', data=" + this.data + '}';
        }

        protected static Result fromMap(Map<?, ?> map) {
            return new Result((String) map.get("error"), (Map) map.get("data"));
        }

        public static Result notImplemented(String str) {
            return new Result("not implemented: " + str);
        }
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return this.mPluginBinder;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String exceptionToString(Throwable th) {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        PrintStream printStream = new PrintStream((OutputStream) byteArrayOutputStream, true);
        th.printStackTrace(printStream);
        printStream.close();
        return byteArrayOutputStream.toString();
    }
}
