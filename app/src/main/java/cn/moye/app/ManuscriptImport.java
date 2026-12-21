package cn.moye.app;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;

/** Read-only decoding and chapter segmentation. No Android, network or library writes. */
final class ManuscriptImport {
 static final int MAX_BYTES=12*1024*1024,MAX_CHARACTERS=3000000,MAX_CHAPTERS=3000;
 enum Encoding { AUTO,UTF8,UTF16LE,UTF16BE,GB18030 }
 enum Problem { TOO_LARGE,EMPTY,INVALID_ENCODING,BINARY,TOO_MANY_CHAPTERS }
 enum Kind { HEADING,PREAMBLE,SINGLE }
 static final class ImportException extends IOException {
  final Problem problem;
  ImportException(Problem value){super(value.name());problem=value;}
 }
 static final class Decoded {
  final String text,sourceHash;final Encoding encoding;final int bomBytes,byteCount;
  Decoded(String value,Encoding enc,int bom,byte[] original){text=value;encoding=enc;bomBytes=bom;byteCount=original.length;sourceHash=hash(original);}
 }
 static final class Chapter {
  final String title,heading,text;final Kind kind;final int characters;
  Chapter(String title,String heading,String text,Kind kind){this.title=title;this.heading=heading;this.text=text;this.kind=kind;characters=text.codePointCount(0,text.length());}
 }
 static final class Result {
  final Decoded decoded;final List<Chapter> chapters;final String prefix;
  final int emptyChapters,duplicateTitles,duplicateBodies,characters;
  Result(Decoded value,List<Chapter> rows,String prefix){
   decoded=value;chapters=Collections.unmodifiableList(rows);this.prefix=prefix;
   Set<String> titles=new HashSet<>(),bodies=new HashSet<>();int empty=0,titleCopies=0,bodyCopies=0,total=0;
   for(Chapter chapter:rows){total+=chapter.characters;if(chapter.text.trim().isEmpty())empty++;else if(!bodies.add(hash(chapter.text.getBytes(StandardCharsets.UTF_8))))bodyCopies++;if(!chapter.title.isEmpty()&&!titles.add(chapter.title))titleCopies++;}
   emptyChapters=empty;duplicateTitles=titleCopies;duplicateBodies=bodyCopies;characters=total;
  }
  String reconstruct(){StringBuilder source=new StringBuilder(prefix);for(Chapter chapter:chapters)source.append(chapter.heading).append(chapter.text);return source.toString();}
 }
 private static final Pattern CHINESE=Pattern.compile("^第[0-9０-９一二三四五六七八九十百千万零〇两壹贰叁肆伍陆柒捌玖拾佰仟]+[章回节卷集部](?:[\\s　:：.、·—-]*.*)?$");
 private static final Pattern MARKDOWN=Pattern.compile("^ {0,3}(#{1,6})[ \\t]+(.+?)\\s*$");
 private static final Pattern FENCE=Pattern.compile("^ {0,3}(`{3,}|~{3,}).*$");
 private static final class Heading {final int start,end;final String title;Heading(int start,int end,String title){this.start=start;this.end=end;this.title=title;}}
 static byte[] read(InputStream source)throws IOException {
  if(source==null)throw new IOException("No input stream");ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
  while((count=source.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(count==0)continue;if(bytes.size()+count>MAX_BYTES)throw new ImportException(Problem.TOO_LARGE);bytes.write(buffer,0,count);}
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();return bytes.toByteArray();
 }
 static Decoded decode(byte[] source,Encoding selected)throws IOException {
  if(source==null||source.length==0)throw new ImportException(Problem.EMPTY);if(source.length>MAX_BYTES)throw new ImportException(Problem.TOO_LARGE);
  Encoding bom=null;int offset=0;
  if(source.length>=4&&((source[0]==0&&source[1]==0&&(source[2]&255)==254&&(source[3]&255)==255)||((source[0]&255)==255&&(source[1]&255)==254&&source[2]==0&&source[3]==0)))throw new ImportException(Problem.INVALID_ENCODING);
  if(source.length>=3&&(source[0]&255)==239&&(source[1]&255)==187&&(source[2]&255)==191){bom=Encoding.UTF8;offset=3;}
  else if(source.length>=2&&(source[0]&255)==255&&(source[1]&255)==254){bom=Encoding.UTF16LE;offset=2;}
  else if(source.length>=2&&(source[0]&255)==254&&(source[1]&255)==255){bom=Encoding.UTF16BE;offset=2;}
  Encoding chosen=selected==Encoding.AUTO?(bom==null?Encoding.UTF8:bom):selected;
  if(bom!=null&&chosen!=bom)throw new ImportException(Problem.INVALID_ENCODING);
  String charset=chosen==Encoding.UTF8?"UTF-8":chosen==Encoding.UTF16LE?"UTF-16LE":chosen==Encoding.UTF16BE?"UTF-16BE":"GB18030";
  final String text;
  try{text=Charset.forName(charset).newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(source,offset,source.length-offset)).toString();}
  catch(CharacterCodingException e){throw new ImportException(Problem.INVALID_ENCODING);}
  if(text.indexOf('\u0000')>=0)throw new ImportException(Problem.BINARY);
  if(text.codePointCount(0,text.length())>MAX_CHARACTERS)throw new ImportException(Problem.TOO_LARGE);
  if(text.trim().isEmpty())throw new ImportException(Problem.EMPTY);
  return new Decoded(text,chosen,offset,source);
 }
 static Result parse(Decoded decoded,boolean split)throws IOException {
  String text=decoded.text;List<Chapter> chapters=new ArrayList<>();if(!split){chapters.add(new Chapter("","",text,Kind.SINGLE));return new Result(decoded,chapters,"");}
  List<Heading> headings=new ArrayList<>();int at=0;char fence=0;int fenceWidth=0;
  while(at<text.length()){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();int end=at;while(end<text.length()&&text.charAt(end)!='\r'&&text.charAt(end)!='\n')end++;int next=end;
   if(next<text.length()&&text.charAt(next)=='\r')next++;if(next<text.length()&&text.charAt(next)=='\n')next++;
   String line=text.substring(at,end);Matcher marker=FENCE.matcher(line);
   if(marker.matches()){String run=marker.group(1);if(fence==0){fence=run.charAt(0);fenceWidth=run.length();}else if(run.charAt(0)==fence&&run.length()>=fenceWidth&&line.substring(line.indexOf(run)+run.length()).trim().isEmpty()){fence=0;fenceWidth=0;}}
   else if(fence==0){String title=heading(line);if(title!=null){if(headings.size()>=MAX_CHAPTERS)throw new ImportException(Problem.TOO_MANY_CHAPTERS);headings.add(new Heading(at,next,title));}}
   at=next;
  }
  if(headings.isEmpty()){chapters.add(new Chapter("","",text,Kind.SINGLE));return new Result(decoded,chapters,"");}
  String before=text.substring(0,headings.get(0).start),prefix="";
  if(before.trim().isEmpty())prefix=before;else chapters.add(new Chapter("","",before,Kind.PREAMBLE));
  if(chapters.size()+headings.size()>MAX_CHAPTERS)throw new ImportException(Problem.TOO_MANY_CHAPTERS);
  for(int i=0;i<headings.size();i++){Heading h=headings.get(i);int end=i+1<headings.size()?headings.get(i+1).start:text.length();chapters.add(new Chapter(h.title,text.substring(h.start,h.end),text.substring(h.end,end),Kind.HEADING));}
  return new Result(decoded,chapters,prefix);
 }
 private static String heading(String line){
  String clean=line.replaceAll("^[\\s　]+|[\\s　]+$","");if(clean.codePointCount(0,clean.length())>100)return null;
  Matcher markdown=MARKDOWN.matcher(line);if(markdown.matches()){String title=markdown.group(2).replaceFirst("[ \\t]+#+[ \\t]*$","").trim();return title.isEmpty()?null:title;}
  return CHINESE.matcher(clean).matches()?clean:null;
 }
 static String hash(byte[] value){try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(value);StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}catch(Exception e){throw new IllegalStateException(e);}}
}
