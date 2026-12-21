package cn.moye.app;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
public class EmergencyResultsTest {
 @Test public void fullOutputCanBeRecoveredWithoutDatabase()throws Exception{Path dir=Files.createTempDirectory("moye-result");try{String body="完整正文。".repeat(3000);File f=dir.resolve("generation-emergency-test.json").toFile();Files.write(f.toPath(),new JSONObject().put("content",body).put("sha256",StorageModels.sha256(body)).toString().getBytes(StandardCharsets.UTF_8));assertEquals(body,EmergencyResults.read(f).getString("content"));assertEquals(1,EmergencyResults.files(dir.toFile()).length);}finally{try(java.util.stream.Stream<Path> paths=Files.list(dir)){for(Path p:(Iterable<Path>)paths::iterator)Files.delete(p);}Files.delete(dir);}}
 @Test public void tamperedEmergencyIsNotPresentedAsValid()throws Exception{Path file=Files.createTempFile("moye-result",".json");try{Files.write(file,new JSONObject().put("content","改动").put("sha256",StorageModels.sha256("原文")).toString().getBytes(StandardCharsets.UTF_8));try{EmergencyResults.read(file.toFile());fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("校验"));}}finally{Files.delete(file);}}
}
