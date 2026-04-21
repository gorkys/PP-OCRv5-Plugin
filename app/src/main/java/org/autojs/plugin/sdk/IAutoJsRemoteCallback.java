package org.autojs.plugin.sdk;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.Map;

/* JADX INFO: loaded from: classes2.dex */
public interface IAutoJsRemoteCallback extends IInterface {

    public static class Default implements IAutoJsRemoteCallback {
        @Override // android.os.IInterface
        public IBinder asBinder() {
            return null;
        }

        @Override // org.autojs.plugin.sdk.IAutoJsRemoteCallback
        public Map call(String str, Map map) throws RemoteException {
            return null;
        }
    }

    Map call(String str, Map map) throws RemoteException;

    public static abstract class Stub extends Binder implements IAutoJsRemoteCallback {
        private static final String DESCRIPTOR = "org.autojs.plugin.sdk.IAutoJsRemoteCallback";
        static final int TRANSACTION_call = 1;

        @Override // android.os.IInterface
        public IBinder asBinder() {
            return this;
        }

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IAutoJsRemoteCallback asInterface(IBinder iBinder) {
            if (iBinder == null) {
                return null;
            }
            IInterface iInterfaceQueryLocalInterface = iBinder.queryLocalInterface(DESCRIPTOR);
            if (iInterfaceQueryLocalInterface != null && (iInterfaceQueryLocalInterface instanceof IAutoJsRemoteCallback)) {
                return (IAutoJsRemoteCallback) iInterfaceQueryLocalInterface;
            }
            return new Proxy(iBinder);
        }

        @Override // android.os.Binder
        public boolean onTransact(int i, Parcel parcel, Parcel parcel2, int i2) throws RemoteException {
            if (i != 1) {
                if (i == 1598968902) {
                    parcel2.writeString(DESCRIPTOR);
                    return true;
                }
                return super.onTransact(i, parcel, parcel2, i2);
            }
            parcel.enforceInterface(DESCRIPTOR);
            Map mapCall = call(parcel.readString(), parcel.readHashMap(getClass().getClassLoader()));
            parcel2.writeNoException();
            parcel2.writeMap(mapCall);
            return true;
        }

        private static class Proxy implements IAutoJsRemoteCallback {
            public static IAutoJsRemoteCallback sDefaultImpl;
            private IBinder mRemote;

            Proxy(IBinder iBinder) {
                this.mRemote = iBinder;
            }

            @Override // android.os.IInterface
            public IBinder asBinder() {
                return this.mRemote;
            }

            public String getInterfaceDescriptor() {
                return Stub.DESCRIPTOR;
            }

            @Override // org.autojs.plugin.sdk.IAutoJsRemoteCallback
            public Map call(String str, Map map) throws RemoteException {
                Parcel parcelObtain = Parcel.obtain();
                Parcel parcelObtain2 = Parcel.obtain();
                try {
                    parcelObtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    parcelObtain.writeString(str);
                    parcelObtain.writeMap(map);
                    if (!this.mRemote.transact(1, parcelObtain, parcelObtain2, 0) && Stub.getDefaultImpl() != null) {
                        return Stub.getDefaultImpl().call(str, map);
                    }
                    parcelObtain2.readException();
                    return parcelObtain2.readHashMap(getClass().getClassLoader());
                } finally {
                    parcelObtain2.recycle();
                    parcelObtain.recycle();
                }
            }
        }

        public static boolean setDefaultImpl(IAutoJsRemoteCallback iAutoJsRemoteCallback) {
            if (Proxy.sDefaultImpl != null || iAutoJsRemoteCallback == null) {
                return false;
            }
            Proxy.sDefaultImpl = iAutoJsRemoteCallback;
            return true;
        }

        public static IAutoJsRemoteCallback getDefaultImpl() {
            return Proxy.sDefaultImpl;
        }
    }
}
