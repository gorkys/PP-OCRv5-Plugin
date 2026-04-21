package org.autojs.plugin.sdk;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;
import java.util.Map;
import org.autojs.plugin.sdk.IAutoJsRemoteCall;
import org.autojs.plugin.sdk.IAutoJsRemoteCallback;
import org.autojs.plugin.sdk.PluginService;

/* JADX INFO: loaded from: classes2.dex */
public abstract class Plugin implements ServiceConnection {
    private final Context mContext;
    private final Object mRuntime;
    private final Context mSelfContext;
    private final Object mTopLevelScope;
    private Connection mConnection = null;
    private boolean mDisconnected = false;

    public interface RemoteCallback {
        Map<String, ?> call(String str, Map<String, ?> map) throws RemoteException;
    }

    public static int getVersion() {
        return 2;
    }

    public abstract String getAssetsScriptDir();

    public ComponentName getService() {
        return null;
    }

    public static class Connection {
        private final IAutoJsRemoteCall mRemoteCall;

        public Connection(IAutoJsRemoteCall iAutoJsRemoteCall) {
            this.mRemoteCall = iAutoJsRemoteCall;
        }

        public Map<String, ?> call(String str, Map<String, ?> map, final RemoteCallback remoteCallback) throws RemoteException {
            Log.i("Plugin", "call: action = " + str + ", args = " + map + ", callback = " + remoteCallback);
            PluginService.Result resultFromMap = PluginService.Result.fromMap(this.mRemoteCall.call(str, map, remoteCallback == null ? null : new IAutoJsRemoteCallback.Stub() { // from class: org.autojs.plugin.sdk.Plugin.Connection.1
                @Override // org.autojs.plugin.sdk.IAutoJsRemoteCallback
                public Map call(String str2, Map map2) throws RemoteException {
                    return remoteCallback.call(str2, map2);
                }
            }));
            Log.i("Plugin", "call: action = " + str + ", result = " + resultFromMap);
            if (!resultFromMap.getError().isEmpty()) {
                throw new RemoteException(resultFromMap.getError());
            }
            return resultFromMap.getData();
        }
    }

    public Plugin(Context context, Context context2, Object obj, Object obj2) {
        this.mRuntime = obj;
        this.mTopLevelScope = obj2;
        this.mContext = context;
        this.mSelfContext = context2;
    }

    public Context getSelfContext() {
        return this.mSelfContext;
    }

    public Object getRuntime() {
        return this.mRuntime;
    }

    public Object getTopLevelScope() {
        return this.mTopLevelScope;
    }

    public Context getContext() {
        return this.mContext;
    }

    public Connection getConnection() {
        return this.mConnection;
    }

    public boolean isDisconnected() {
        return this.mDisconnected;
    }

    public Connection requireConnection() throws RemoteException {
        Connection connection = this.mConnection;
        if (connection != null) {
            return connection;
        }
        if (this.mDisconnected) {
            throw new RemoteException("plugin disconnected: " + getClass() + ": " + this);
        }
        throw new RemoteException("plugin is not connected: " + getClass() + ": " + this);
    }

    public Connection waitForConnection() throws InterruptedException, RemoteException {
        Connection connection = this.mConnection;
        if (connection != null) {
            return connection;
        }
        if (this.mDisconnected) {
            throw new RemoteException("plugin disconnected: " + getClass() + ": " + this);
        }
        synchronized (this) {
            Connection connection2 = this.mConnection;
            if (connection2 != null) {
                return connection2;
            }
            wait();
            if (this.mDisconnected) {
                throw new RemoteException("plugin disconnected: " + getClass() + ": " + this);
            }
            return this.mConnection;
        }
    }

    @Override // android.content.ServiceConnection
    public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
        IAutoJsRemoteCall iAutoJsRemoteCallAsInterface = IAutoJsRemoteCall.Stub.asInterface(iBinder);
        try {
            iBinder.linkToDeath(new IBinder.DeathRecipient() { // from class: org.autojs.plugin.sdk.Plugin.1
                @Override // android.os.IBinder.DeathRecipient
                public void binderDied() {
                    Plugin.this.onServiceDisconnected();
                }
            }, 0);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        synchronized (this) {
            this.mConnection = new Connection(iAutoJsRemoteCallAsInterface);
            notifyAll();
        }
    }

    @Override // android.content.ServiceConnection
    public void onServiceDisconnected(ComponentName componentName) {
        onServiceDisconnected();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void onServiceDisconnected() {
        this.mDisconnected = true;
        synchronized (this) {
            this.mConnection = null;
            notifyAll();
        }
    }
}
