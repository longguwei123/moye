package cn.moye.app;

import org.junit.Test;
import java.io.*;
import java.nio.charset.*;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ManuscriptImportTest {
 ManuscriptImport.Result parse(String text,boolean split)throws Exception{return ManuscriptImport.parse(ManuscriptImport.decode(text.getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO),split);}
 void problem(ManuscriptImport.Problem expected,byte[] bytes,ManuscriptImport.Encoding encoding)throws Exception{try{ManuscriptImport.decode(bytes,encoding);fail("Import should be refused");}catch(ManuscriptImport.ImportException e){assertEquals(expected,e.problem);}}
 @Test public void splitRetainsEveryCharacterAroundHeadingsAndPreamble()throws Exception{
  String source="卷首语\r\n  保留缩进🙂\r\n\r\n第一章 雨夜\r\n\t正文甲\r\n\r\n第二章 重逢\n正文乙\r尾行  ";ManuscriptImport.Result r=parse(source,true);
  assertEquals(3,r.chapters.size());assertEquals(ManuscriptImport.Kind.PREAMBLE,r.chapters.get(0).kind);assertEquals("第一章 雨夜\r\n",r.chapters.get(1).heading);assertEquals("\t正文甲\r\n\r\n",r.chapters.get(1).text);assertEquals(source,r.reconstruct());
 }
 @Test public void leadingBlankLinesArePreservedWithoutInventingEmptyPreamble()throws Exception{
  String source="\r\n\t \n第一章 开端\n正文\n";ManuscriptImport.Result r=parse(source,true);assertEquals(1,r.chapters.size());assertEquals("\r\n\t \n",r.prefix);assertEquals(source,r.reconstruct());
 }
 @Test public void singleChapterModeKeepsTitlesAndMarkdownLiterally()throws Exception{
  String source="# 作品名\n\n第一章\n正文\n第二章\n尾声\n";ManuscriptImport.Result r=parse(source,false);assertEquals(1,r.chapters.size());assertEquals(ManuscriptImport.Kind.SINGLE,r.chapters.get(0).kind);assertEquals(source,r.chapters.get(0).text);assertEquals(source,r.reconstruct());
 }
 @Test public void noHeadingUsesWholeTextAndCountsCodePoints()throws Exception{
  ManuscriptImport.Result r=parse("一🙂\r\n二",true);assertEquals(1,r.chapters.size());assertEquals(5,r.characters);assertEquals("一🙂\r\n二",r.reconstruct());
 }
 @Test public void markdownTitlesAreRecognizedButFencedExamplesStayBody()throws Exception{
  String source="# 雨夜 #\n正文\n```text\n## 假章节\n第一章 示例\n```\n~~~\n## 另一个例子\n~~~\n## 来客\n结尾";ManuscriptImport.Result r=parse(source,true);
  assertEquals(2,r.chapters.size());assertEquals("雨夜",r.chapters.get(0).title);assertTrue(r.chapters.get(0).text.contains("## 假章节"));assertEquals("来客",r.chapters.get(1).title);assertEquals(source,r.reconstruct());
 }
 @Test public void aShorterOrDifferentFenceCannotCloseExampleBlock()throws Exception{
  String source="第一章\n````\n```\n~~~\n第二章 示例\n````\n第三章\n正文";ManuscriptImport.Result r=parse(source,true);assertEquals(2,r.chapters.size());assertEquals("第三章",r.chapters.get(1).title);assertEquals(source,r.reconstruct());
 }
 @Test public void duplicateAndEmptyChaptersWarnWithoutDroppingAnything()throws Exception{
  String source="第一章\n同一段\n第一章\n同一段\n第三章\n第四章\n";ManuscriptImport.Result r=parse(source,true);assertEquals(4,r.chapters.size());assertEquals(1,r.duplicateTitles);assertEquals(1,r.duplicateBodies);assertEquals(2,r.emptyChapters);assertEquals(source,r.reconstruct());
 }
 @Test public void recognizesChineseFinancialAndFullWidthNumbers()throws Exception{
  ManuscriptImport.Result r=parse("第壹佰章　归来\n甲\n第１２回 来信\n乙",true);assertEquals(2,r.chapters.size());assertEquals("第１２回 来信",r.chapters.get(1).title);
 }
 @Test public void longNarrativeLineIsNotAChapterHeading()throws Exception{
  String source="第一章"+repeat('甲',120)+"\n正文";ManuscriptImport.Result r=parse(source,true);assertEquals(ManuscriptImport.Kind.SINGLE,r.chapters.get(0).kind);assertEquals(source,r.reconstruct());
 }
 @Test public void utf8BomIsMetadataNotInsertedIntoText()throws Exception{
  byte[] text="第一章\r\n正文🙂".getBytes(StandardCharsets.UTF_8),bytes=new byte[text.length+3];bytes[0]=(byte)0xef;bytes[1]=(byte)0xbb;bytes[2]=(byte)0xbf;System.arraycopy(text,0,bytes,3,text.length);
  ManuscriptImport.Decoded decoded=ManuscriptImport.decode(bytes,ManuscriptImport.Encoding.AUTO);assertEquals(ManuscriptImport.Encoding.UTF8,decoded.encoding);assertEquals(3,decoded.bomBytes);assertEquals("第一章\r\n正文🙂",decoded.text);assertNotEquals(ManuscriptImport.hash(text),decoded.sourceHash);problem(ManuscriptImport.Problem.INVALID_ENCODING,bytes,ManuscriptImport.Encoding.GB18030);
 }
 @Test public void autoSupportsBothUtf16BomsAndPreservesSurrogates()throws Exception{
  for(boolean little:new boolean[]{true,false}){byte[] text="正文🙂\r\n".getBytes(little?StandardCharsets.UTF_16LE:StandardCharsets.UTF_16BE),bytes=new byte[text.length+2];bytes[0]=(byte)(little?255:254);bytes[1]=(byte)(little?254:255);System.arraycopy(text,0,bytes,2,text.length);ManuscriptImport.Decoded d=ManuscriptImport.decode(bytes,ManuscriptImport.Encoding.AUTO);assertEquals("正文🙂\r\n",d.text);assertEquals(little?ManuscriptImport.Encoding.UTF16LE:ManuscriptImport.Encoding.UTF16BE,d.encoding);assertEquals(2,d.bomBytes);}
 }
 @Test public void gb18030RequiresAnExplicitChoiceAndNeverSilentReplacement()throws Exception{
  byte[] bytes="第一章 雨夜\n龙归来🙂".getBytes(Charset.forName("GB18030"));problem(ManuscriptImport.Problem.INVALID_ENCODING,bytes,ManuscriptImport.Encoding.AUTO);assertEquals("第一章 雨夜\n龙归来🙂",ManuscriptImport.decode(bytes,ManuscriptImport.Encoding.GB18030).text);
  problem(ManuscriptImport.Problem.INVALID_ENCODING,new byte[]{(byte)0x81},ManuscriptImport.Encoding.GB18030);problem(ManuscriptImport.Problem.INVALID_ENCODING,new byte[]{(byte)0xc3,0x28},ManuscriptImport.Encoding.UTF8);problem(ManuscriptImport.Problem.INVALID_ENCODING,new byte[]{65},ManuscriptImport.Encoding.UTF16LE);
 }
 @Test public void binaryEmptyAndUnsupportedUtf32AreRejected()throws Exception{
  problem(ManuscriptImport.Problem.BINARY,new byte[]{65,0,66},ManuscriptImport.Encoding.UTF8);problem(ManuscriptImport.Problem.EMPTY," \t\r\n".getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO);problem(ManuscriptImport.Problem.EMPTY,new byte[0],ManuscriptImport.Encoding.AUTO);problem(ManuscriptImport.Problem.INVALID_ENCODING,new byte[]{(byte)0xff,(byte)0xfe,0,0,65,0,0,0},ManuscriptImport.Encoding.AUTO);
 }
 @Test public void readStopsAtSizeLimitBeforeParsing()throws Exception{
  InputStream large=new InputStream(){long remaining=(long)ManuscriptImport.MAX_BYTES+1;public int read(){return remaining-->0?65:-1;}public int read(byte[] bytes,int offset,int length){if(remaining<=0)return -1;int n=(int)Math.min(remaining,length);Arrays.fill(bytes,offset,offset+n,(byte)65);remaining-=n;return n;}};
  try{ManuscriptImport.read(large);fail();}catch(ManuscriptImport.ImportException e){assertEquals(ManuscriptImport.Problem.TOO_LARGE,e.problem);}
 }
 @Test public void cancelledReadingCannotProduceACompletedImport()throws Exception{
  Thread.currentThread().interrupt();try{ManuscriptImport.read(new ByteArrayInputStream("正文".getBytes(StandardCharsets.UTF_8)));fail();}catch(InterruptedIOException expected){}finally{Thread.interrupted();}
 }
 @Test public void chapterLimitFailsExplicitlyButSingleChapterRemainsPossible()throws Exception{
  StringBuilder source=new StringBuilder();for(int i=0;i<=ManuscriptImport.MAX_CHAPTERS;i++)source.append("第").append(i).append("章\n正文\n");try{parse(source.toString(),true);fail();}catch(ManuscriptImport.ImportException e){assertEquals(ManuscriptImport.Problem.TOO_MANY_CHAPTERS,e.problem);}assertEquals(1,parse(source.toString(),false).chapters.size());
 }
 @Test public void codePointLimitIsSeparateFromByteLimit()throws Exception{problem(ManuscriptImport.Problem.TOO_LARGE,repeat('a',ManuscriptImport.MAX_CHARACTERS+1).getBytes(StandardCharsets.UTF_8),ManuscriptImport.Encoding.AUTO);}
 static String repeat(char value,int count){char[] chars=new char[count];Arrays.fill(chars,value);return new String(chars);}
}
