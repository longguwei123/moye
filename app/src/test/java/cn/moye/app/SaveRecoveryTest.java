package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SaveRecoveryTest {
 @Test public void failedSnapshotSurvivesOwnerAndIsIsolated()throws Exception{SaveRecovery recovery=new SaveRecovery();JSONObject input=new JSONObject().put("text","没有保存的正文");recovery.failed(input,new java.io.IOException("disk full"));input.put("text","后来内容");JSONObject restored=recovery.snapshot();assertEquals("没有保存的正文",restored.getString("text"));restored.put("text","新页面编辑");assertEquals("没有保存的正文",recovery.snapshot().getString("text"));assertEquals("disk full",recovery.error());}
 @Test public void successfulNewerWriteClearsFailure()throws Exception{SaveRecovery recovery=new SaveRecovery();recovery.failed(new JSONObject(),new Exception("failed"));recovery.succeeded();assertNull(recovery.snapshot());assertEquals("",recovery.error());}
}
