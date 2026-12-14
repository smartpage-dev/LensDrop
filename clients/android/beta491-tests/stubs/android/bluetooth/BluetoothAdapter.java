package android.bluetooth;
public class BluetoothAdapter {
 public boolean enabled=true,denied; public BluetoothDevice device=new BluetoothDevice();public boolean isEnabled(){if(denied)throw new SecurityException();return enabled;}
 public boolean cancelDiscovery(){return true;} public BluetoothDevice getRemoteDevice(String address){return device;}
}
