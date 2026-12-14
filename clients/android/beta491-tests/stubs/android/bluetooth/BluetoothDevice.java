package android.bluetooth;
import java.io.IOException;import java.util.UUID;
public class BluetoothDevice {
 public static final int BOND_BONDED=12;public int bond=BOND_BONDED;public boolean socketFailure;public BluetoothSocket socket=new BluetoothSocket();
 public int getBondState(){return bond;}public BluetoothSocket createRfcommSocketToServiceRecord(UUID uuid)throws IOException{if(socketFailure)throw new IOException("fixture");return socket;}
}
