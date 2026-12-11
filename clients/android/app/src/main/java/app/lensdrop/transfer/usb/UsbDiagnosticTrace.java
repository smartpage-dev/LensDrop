package app.lensdrop.transfer.usb;

import java.util.*;

/** Fixed-schema, bounded diagnostic ring. No raw strings, identifiers or image data enter it. */
final class UsbDiagnosticTrace {
    static final int LIMIT=1024, MAX_TEXT=120000;
    enum Kind { DESK_OPEN, FOREGROUND, BACKGROUND, CAMERA_START, CAMERA_ARMED, CAMERA_PENDING, CAMERA_SAVED, CAMERA_REJECTED, CAMERA_SKIPPED, CAMERA_DUPLICATE, CAMERA_FINISH, CAMERA_INTERRUPTED, CAMERA_PERMISSION_DENIED, CAMERA_PERMISSION_TIMEOUT, CAMERA_NOT_FOUND, CAMERA_START_FAILED, CAPTURE_COMMITTED, UPLOAD_MODE, UPLOAD_SWITCH, ADMISSION, OUTPUT_SWITCH, GATE_OPEN, GATE_NOT_FOREGROUND, GATE_SCOPE_CHANGED, GATE_PERMISSION, GATE_OWNER, GATE_CLOSING, GATE_NOT_ARMED, GATE_DRAIN, GATE_ABORT, GATE_PENDING, GATE_QUIET, GATE_DISABLED, RESOURCE_PAUSE, RESOURCE_SAMPLE, CAMERA_DETACHED, MEMORY_PAUSE, OUTPUT_START, OUTPUT_READY, OUTPUT_DEFERRED, OUTPUT_FAILED, UPLOAD_START, UPLOAD_RECEIPT, UPLOAD_DEFERRED, UPLOAD_RETRY, UPLOAD_BLOCKED, ASSET_FAILED, MEDIA_ERROR, QUEUE_EDIT, CAMERA_ATTEMPT_REASON, CAMERA_COPY_FAILURE, CAMERA_TRANSFER, CAMERA_VALIDATION, CAMERA_PROCESSING, MEMORY_SAMPLE, MEDIA_PICK, THERMAL_PROFILE, RESOURCE_GATE, CAMERA_START_BLOCKED, CAMERA_RESOURCE_STOP, TICKET_PREVIEW, TICKET_REQUEST, TICKET_LEDGER_SAVED, TICKET_CONNECT, TICKET_CONNECTED, TICKET_WRITE, TICKET_SENT, TICKET_FAILED_BEFORE_SEND, TICKET_UNKNOWN, TICKET_REJECTED, TICKET_CANCELLED, AUTO_MEDIA_START, AUTO_MEDIA_END, AUTO_MEDIA_DEFERRED, AUTO_MEDIA_ERROR, AUTO_UPLOAD_START, AUTO_UPLOAD_RECEIPT, AUTO_UPLOAD_DEFERRED, AUTO_UPLOAD_RETRY, AUTO_UPLOAD_BLOCKED, AUTO_REGISTER, AUTO_CHUNK, AUTO_STAGE }
    enum CopyStage { UNKNOWN, TRANSFER_OR_SYNC, HASH, STRUCTURE, METADATA_RECHECK, DECODE, REPEAT_CONFLICT, LOCAL_COMMIT }
    enum CameraReason { OBJECT_INFO_NOT_READY, ASSOCIATION_OBJECT, NON_JPEG_FORMAT, JPEG_METADATA_INVALID, METADATA_CHANGED }
    enum Error { NONE, LANE_BUSY, VALIDATED_INTERNET, VPN, LOCAL_DEFERRED, IO, PROTOCOL, IDENTITY, SERVER_LIMIT, SERVER_OTHER, AUTH, QUOTA, RATE_LIMIT, SERVER_UNAVAILABLE }
    static Error error(String code){if(code==null||code.equals("none"))return Error.NONE;switch(code){case "network_lane_busy":return Error.LANE_BUSY;case "waiting_for_validated_internet":return Error.VALIDATED_INTERNET;case "waiting_for_vpn_internet":return Error.VPN;case "local_work_deferred":return Error.LOCAL_DEFERRED;case "paused_or_network_io":return Error.IO;case "network_or_protocol_error":case "invalid_response":case "usb_invalid_offset":case "usb_invalid_state":case "usb_invalid_upload_id":case "usb_no_progress":return Error.PROTOCOL;case "usb_upload_identity_mismatch":case "usb_event_identity_mismatch":case "usb_receipt_mismatch":case "usb_source_size_changed":case "immutable_dispatch_identity_changed":return Error.IDENTITY;case "usb_server_limits":case "usb_camera_ingress_required":return Error.SERVER_LIMIT;case "device_revoked":case "device_token_invalid_or_revoked":case "http_401":case "http_403":return Error.AUTH;case "event_quota_reached":case "cloud_storage_low":case "http_507":return Error.QUOTA;case "http_429":case "rate_limited":return Error.RATE_LIMIT;case "http_500":case "http_502":case "http_503":case "http_504":return Error.SERVER_UNAVAILABLE;default:return Error.SERVER_OTHER;}}
    static final class Entry {
        final long time,a,b;final Kind kind;
        Entry(long time,Kind kind,long a,long b){this.time=time;this.kind=kind;this.a=a;this.b=b;}
        String line(){return time+"\t"+kind.name()+"\t"+a+"\t"+b;}
    }
    private final ArrayDeque<Entry> entries=new ArrayDeque<>();
    private long dropped;private boolean dirty;
    synchronized void add(long time,Kind kind,long a,long b){if(kind==null||time<0)return;if(entries.size()==LIMIT){entries.removeFirst();dropped++;}entries.addLast(new Entry(time,kind,a,b));dirty=true;}
    synchronized List<Entry> entries(){return new ArrayList<>(entries);}
    synchronized long dropped(){return dropped;}
    synchronized String takeDirty(){if(!dirty)return null;String value=encode();dirty=false;return value;}
    synchronized String encode(){StringBuilder b=new StringBuilder("1\t"+dropped+"\n");for(Entry e:entries)b.append(e.line()).append('\n');return b.toString();}
    static UsbDiagnosticTrace decode(String text){UsbDiagnosticTrace t=new UsbDiagnosticTrace();if(text==null||text.isEmpty())return t;if(text.length()>MAX_TEXT)return t;try{String[] lines=text.split("\n");String[] head=lines[0].split("\t");if(head.length!=2||!head[0].equals("1")||lines.length>LIMIT+1)return t;t.dropped=Long.parseLong(head[1]);if(t.dropped<0)return new UsbDiagnosticTrace();for(int i=1;i<lines.length;i++){String[] f=lines[i].split("\t");if(f.length!=4)return new UsbDiagnosticTrace();long at=Long.parseLong(f[0]);if(at<0)return new UsbDiagnosticTrace();t.entries.add(new Entry(at,Kind.valueOf(f[1]),Long.parseLong(f[2]),Long.parseLong(f[3])));}return t;}catch(RuntimeException e){return new UsbDiagnosticTrace();}}
    static Kind gate(boolean foreground,boolean dead,boolean sameScope,boolean busy,boolean acquiring,boolean armed,boolean drain,boolean abort,boolean closing,int pending,boolean permission,boolean owner,long changed,long now,boolean outputPaused,boolean canUpload){
        if(!foreground||dead)return Kind.GATE_NOT_FOREGROUND;if(!sameScope)return Kind.GATE_SCOPE_CHANGED;if(permission)return Kind.GATE_PERMISSION;if(owner)return Kind.GATE_OWNER;if(closing)return Kind.GATE_CLOSING;if(acquiring){if(!armed)return Kind.GATE_NOT_ARMED;if(drain)return Kind.GATE_DRAIN;if(abort)return Kind.GATE_ABORT;if(pending!=0)return Kind.GATE_PENDING;if(now<changed||now-changed<UsbLiveWork.QUIET_MS)return Kind.GATE_QUIET;}else if(busy)return Kind.GATE_OWNER;if(outputPaused&&!canUpload)return Kind.GATE_DISABLED;return Kind.GATE_OPEN;
    }
}
