from pathlib import Path
root=Path('/mnt/data/lensdrop_h513_work')
store=root/'cloud/src/store.cjs'; s=store.read_text(); anchor="    require('./early-delivery.cjs').migrate(this);"; assert anchor in s;s=s.replace(anchor,anchor+"\n    require('./camera-inbox.cjs').migrate(this);");store.write_text(s)
server=root/'cloud/src/server.cjs';s=server.read_text();anchor="const eventManagement = require('./event-management.cjs');";assert anchor in s;s=s.replace(anchor,anchor+"\nconst cameraInbox = require('./camera-inbox.cjs');")
anchor="    if (method === 'GET' && p === '/v1/device/gallery') {";assert anchor in s;s=s.replace(anchor,'''    if(method==='GET'&&p==='/v1/device/camera-inbox'){
      const dev=device(req);return json(res,200,cameraInbox.list(store,dev.event_id,dev.id));
    }
    let ci=/^\\/v1\\/events\\/([0-9a-f-]+)\\/camera-inbox$/.exec(p);
    if(ci&&method==='GET'){admin(req);eventManagement.event(store,ci[1]);return json(res,200,cameraInbox.list(store,ci[1],null));}
    ci=/^\\/v1\\/device\\/camera-inbox\\/([0-9a-f-]+)\\/ack$/.exec(p);
    if(ci&&method==='POST'){const dev=device(req);await readJSON(req);return json(res,200,cameraInbox.acknowledge(store,ci[1],dev));}
    ci=/^\\/v1\\/events\\/([0-9a-f-]+)\\/camera-inbox\\/([0-9a-f-]+)\\/ack$/.exec(p);
    if(ci&&method==='POST'){admin(req);await readJSON(req);return json(res,200,cameraInbox.acknowledge(store,ci[2],{admin:true,event_id:ci[1]}));}
''' + anchor)
anchor="      const filename = text(b.filename, 240);";assert anchor in s;s=s.replace(anchor,"      const ingestSource=cameraInbox.source(b);\n"+anchor)
anchor="&& old.archive_private === archivePrivate && (old.delivery_id || null)";assert anchor in s;s=s.replace(anchor,"&& old.archive_private === archivePrivate && old.ingest_source === ingestSource && (old.delivery_id || null)")
anchor="'INSERT INTO uploads(id,event_id,device_id,client_id,filename,size,sha256,created,updated,is_test,delivery_id,archive_private) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)'"; assert anchor in s;s=s.replace(anchor,"'INSERT INTO uploads(id,event_id,device_id,client_id,filename,size,sha256,created,updated,is_test,delivery_id,archive_private,ingest_source) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)'")
anchor='t, t, isTest, b.delivery_id || null,archivePrivate);'; assert anchor in s;s=s.replace(anchor,'t, t, isTest, b.delivery_id || null,archivePrivate,ingestSource);')
anchor='            workflow.linkPrintsForPhoto(store,photoId);';assert anchor in s;s=s.replace(anchor,anchor+'\n            cameraInbox.record(store,u,photoId);')
anchor='dual_collections_v1:true,early_guest_qr_v1:true'; assert anchor in s; s=s.replace(anchor,'dual_collections_v1:true,early_guest_qr_v1:true,camera_inbox_v1:true')
server.write_text(s)
ops=root/'cloud/src/operations.cjs';s=ops.read_text();s=s.replace("if (v > 11)","if (v > 12)");ops.write_text(s)
pkg=root/'cloud/package.json';s=pkg.read_text();s=s.replace('0.2.0-alpha.12-hostinger.5.12.1','0.2.0-alpha.13-hostinger.5.13');pkg.write_text(s)
