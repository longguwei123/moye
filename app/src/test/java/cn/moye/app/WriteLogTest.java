package cn.moye.app;

import org.json.JSONObject;
import org.junit.Test;

import java.time.LocalDate;

import static org.junit.Assert.assertEquals;

/** The writing log is a counter, so it must stay accurate and never throw. */
public class WriteLogTest {

 @Test public void firstRecordStartsTheStreak()throws Exception {
  JSONObject book=new JSONObject();
  WriteLog.record(book,120);
  assertEquals(120,WriteLog.today(book));
  assertEquals(1,WriteLog.streak(book));
 }

 @Test public void repeatedRecordsAccumulate()throws Exception {
  JSONObject book=new JSONObject();
  WriteLog.record(book,120);
  WriteLog.record(book,80);
  assertEquals(200,WriteLog.today(book));
 }

 @Test public void deletingTextDoesNotGoNegative()throws Exception {
  JSONObject book=new JSONObject();
  WriteLog.record(book,50);
  WriteLog.record(book,-500);
  assertEquals(0,WriteLog.today(book));
 }

 @Test public void yesterdayContinuesTheStreak()throws Exception {
  JSONObject book=new JSONObject().put("writeLog",new JSONObject()
   .put("date",LocalDate.now().minusDays(1).toString()).put("today",700).put("streak",4));
  WriteLog.record(book,100);
  assertEquals("今天应从 0 开始计",100,WriteLog.today(book));
  assertEquals(5,WriteLog.streak(book));
 }

 @Test public void aGapRestartsTheStreak()throws Exception {
  JSONObject book=new JSONObject().put("writeLog",new JSONObject()
   .put("date",LocalDate.now().minusDays(5).toString()).put("today",700).put("streak",9));
  WriteLog.record(book,60);
  assertEquals(1,WriteLog.streak(book));
  assertEquals(60,WriteLog.today(book));
 }

 @Test public void corruptLogNeverThrows()throws Exception {
  JSONObject book=new JSONObject().put("writeLog",new JSONObject().put("date","不是日期").put("streak","x"));
  WriteLog.record(book,30);
  assertEquals("损坏的日期只重置连续天数",1,WriteLog.streak(book));
  assertEquals(30,WriteLog.today(book));
 }

 @Test public void missingLogReadsAsZero(){
  assertEquals(0,WriteLog.today(new JSONObject()));
  assertEquals(0,WriteLog.streak(new JSONObject()));
  assertEquals(0,WriteLog.today(null));
  assertEquals(0,WriteLog.streak(null));
 }

 @Test public void aStaleLogReportsNoCurrentStreak()throws Exception {
  JSONObject book=new JSONObject().put("writeLog",new JSONObject()
   .put("date",LocalDate.now().minusDays(2).toString()).put("streak",6));
  assertEquals(0,WriteLog.streak(book));
 }
}
