package cn.moye.app;

import org.json.*;

/** Retains failed input snapshots across Activity recreation in the same process. */
final class SaveRecovery {
 static final SaveRecovery PROCESS=new SaveRecovery();
 private String snapshot,error;
 synchronized void failed(JSONObject value,Exception failure){snapshot=value.toString();error=String.valueOf(failure.getMessage());}
 synchronized void succeeded(){snapshot=null;error=null;}
 synchronized JSONObject snapshot()throws JSONException{return snapshot==null?null:new JSONObject(snapshot);}
 synchronized String error(){return error==null?"":error;}
}
