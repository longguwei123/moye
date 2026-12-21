package cn.moye.app;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A data-driven starting kit for a novel.
 *
 * <p>Packs are JSON, not code: the app ships a set under {@code assets/packs/} and the author can
 * add their own at runtime, so the number of genres is not limited by this class. Each pack carries
 * a one-page skeleton, characters <em>with a speech profile each</em>, world rules, a chapter
 * outline, opening lines and a sensory detail bank.
 *
 * <p>Applying a pack writes into the real models — {@link Knowledge} for lore, {@link PlanTree} for
 * the outline, {@link GuidedStory} for the skeleton — so context assembly, prompts and the planning
 * screens consume it immediately. Nothing is confirmed on the author's behalf.
 */
final class StoryPack {

 static final int MAX_CAST=12,MAX_WORLD=14,MAX_CHAPTERS=60,MAX_LINES=40;
 static final String NAME_LIMIT="开局包";

 static final class Cast {
  final String name,faction,relations,voice,details;
  final String[] aliases;
  Cast(String name,String[] aliases,String faction,String relations,String voice,String details){
   this.name=name;this.aliases=aliases;this.faction=faction;this.relations=relations;this.voice=voice;this.details=details;
  }
 }

 static final class World {
  final String kind,name,details;
  World(String kind,String name,String details){this.kind=kind;this.name=name;this.details=details;}
 }

 static final class Chapter {
  final String title,goal,details,place,hook;
  Chapter(String title,String goal,String details,String place,String hook){
   this.title=title;this.goal=goal;this.details=details;this.place=place;this.hook=hook;
  }
 }

 static final class Pack {
  final String id,name,note,title,idea,genre,volume,arc,source,raw;
  final String[] skeleton;
  final Cast[] cast;
  final World[] world;
  final Chapter[] chapters;
  final String[] openings,seeds;

  Pack(String source,String raw,String id,String name,String note,String title,String idea,String genre,String volume,String arc,
       String[] skeleton,Cast[] cast,World[] world,Chapter[] chapters,String[] openings,String[] seeds){
   this.source=source;this.raw=raw;this.id=id;this.name=name;this.note=note;this.title=title;this.idea=idea;this.genre=genre;
   this.volume=volume;this.arc=arc;this.skeleton=skeleton;this.cast=cast;this.world=world;this.chapters=chapters;
   this.openings=openings;this.seeds=seeds;
  }

  boolean imported(){return "user".equals(source);}

  String label(){return name+" · "+note;}

  int staticCharacters(){
   int total=0;
   for(World item:world)if("static".equals(item.kind))total+=item.details.length()+item.name.length()+12;
   return total;
  }

  String preview(){
   StringBuilder out=new StringBuilder();
   out.append("《").append(title).append("》").append(genre.isEmpty()?"":"　"+genre).append('\n').append(idea).append("\n\n");
   out.append("人物（含口吻）\n");
   for(Cast c:cast)out.append("· ").append(c.name).append("　").append(c.voice).append('\n');
   out.append("\n世界设定\n");
   for(World w:world)out.append("· ").append("static".equals(w.kind)?"铁律":"设定").append("｜").append(w.name).append("：").append(w.details).append('\n');
   out.append("\n").append(volume).append("　").append(arc).append('\n');
   out.append("细纲 ").append(chapters.length).append(" 章\n");
   for(int i=0;i<chapters.length;i++)out.append(i+1).append(". ").append(chapters[i].title).append("　").append(chapters[i].goal).append('\n');
   out.append("\n开场句　").append(openings.length).append(" 条　感官细节　").append(seeds.length).append(" 条\n\n");
   out.append("这些会写进人物卡、设定库和章节规划，全部可以改、可以删。");
   return out.toString();
  }
 }

 /* ---------- parsing ---------- */

 static Pack parse(String source,String raw)throws JSONException{
  if(raw==null||raw.trim().isEmpty())throw new JSONException("开局包内容为空");
  JSONObject object=new JSONObject(raw.trim());
  String id=text(object,"id",60,true),name=text(object,"name",40,true),note=text(object,"note",80,false);
  String title=text(object,"title",80,true),idea=text(object,"idea",400,true),genre=text(object,"genre",20,false);
  String volume=text(object,"volume",60,false),arc=text(object,"arc",60,false);
  if(volume.isEmpty())volume="第一卷";
  if(arc.isEmpty())arc="主线";

  JSONObject skeletonObject=object.optJSONObject("skeleton");
  if(skeletonObject==null)throw new JSONException("开局包缺少 skeleton");
  String[] skeleton=new String[GuidedStory.KEYS.length];
  for(int i=0;i<GuidedStory.KEYS.length;i++){
   String key=GuidedStory.KEYS[i];
   String value=text(skeletonObject,key,GuidedStory.LIMITS[i],true);
   skeleton[i]=value;
  }

  JSONArray castRows=object.optJSONArray("cast");
  if(castRows==null||castRows.length()==0)throw new JSONException("开局包缺少 cast（至少需要一个人物）");
  if(castRows.length()>MAX_CAST)throw new JSONException("开局包人物最多"+MAX_CAST+"个");
  Cast[] cast=new Cast[castRows.length()];
  for(int i=0;i<castRows.length();i++){
   JSONObject row=castRows.getJSONObject(i);
   cast[i]=new Cast(text(row,"name",80,true),strings(row,"aliases",8,40),text(row,"faction",80,false),
    text(row,"relations",400,false),text(row,"voice",400,true),text(row,"details",1200,true));
  }

  JSONArray worldRows=object.optJSONArray("world");
  World[] world=new World[worldRows==null?0:worldRows.length()];
  if(world.length>MAX_WORLD)throw new JSONException("开局包设定最多"+MAX_WORLD+"条");
  for(int i=0;i<world.length;i++){
   JSONObject row=worldRows.getJSONObject(i);
   String kind=text(row,"kind",20,true);
   if(!kind.equals("static")&&!kind.equals("dynamic"))throw new JSONException("设定类型只能是 static 或 dynamic");
   world[i]=new World(kind,text(row,"name",80,true),text(row,"details",1200,true));
  }

  JSONArray chapterRows=object.optJSONArray("chapters");
  if(chapterRows==null||chapterRows.length()==0)throw new JSONException("开局包至少需要一章细纲");
  if(chapterRows.length()>MAX_CHAPTERS)throw new JSONException("开局包细纲最多"+MAX_CHAPTERS+"章");
  Chapter[] chapters=new Chapter[chapterRows.length()];
  for(int i=0;i<chapters.length;i++){
   JSONObject row=chapterRows.getJSONObject(i);
   chapters[i]=new Chapter(text(row,"title",80,true),text(row,"goal",300,true),text(row,"details",400,false),
    text(row,"place",80,false),text(row,"hook",200,false));
  }

  Pack pack=new Pack(source,raw,id,name,note,title,idea,genre,volume,arc,skeleton,cast,world,chapters,
   strings(object,"openings",MAX_LINES,200),strings(object,"seeds",MAX_LINES,80));
  if(pack.staticCharacters()>Knowledge.MAX_STATIC_CHARS)throw new JSONException("开局包的铁律合计超过"+Knowledge.MAX_STATIC_CHARS+"字");
  return pack;
 }

 private static String text(JSONObject row,String key,int limit,boolean required)throws JSONException{
  Object value=row.opt(key);
  if(value==null||value==JSONObject.NULL){
   if(required)throw new JSONException("开局包缺少字段："+key);
   return "";
  }
  if(!(value instanceof String))throw new JSONException("开局包字段必须是文本："+key);
  String text=((String)value).trim();
  if(required&&text.isEmpty())throw new JSONException("开局包字段不能为空："+key);
  if(text.length()>limit)throw new JSONException("开局包字段过长："+key+"（最多"+limit+"字）");
  return text;
 }

 private static String[] strings(JSONObject row,String key,int count,int limit)throws JSONException{
  JSONArray array=row.optJSONArray(key);
  if(array==null)return new String[0];
  if(array.length()>count)throw new JSONException("开局包字段 "+key+" 最多"+count+"条");
  List<String> out=new ArrayList<>();
  for(int i=0;i<array.length();i++){
   Object value=array.get(i);
   if(!(value instanceof String))throw new JSONException("开局包字段 "+key+" 必须是文本数组");
   String text=((String)value).trim();
   if(text.isEmpty())continue;
   if(text.length()>limit)throw new JSONException("开局包字段 "+key+" 单条超过"+limit+"字");
   out.add(text);
  }
  return out.toArray(new String[0]);
 }

 private static JSONArray array(String[] values){
  JSONArray out=new JSONArray();
  for(String value:values)out.put(value);
  return out;
 }

 /* ---------- applying ---------- */

 /** Writes the pack into the real models. Refuses to touch a book that already has content. */
 static void apply(JSONObject book,Pack pack)throws JSONException{
  if(pack==null)throw new JSONException("没有选择开局包");
  if(book==null)throw new JSONException("还没有打开的作品");
  JSONArray chapters=book.optJSONArray("chapters");
  if(chapters!=null&&chapters.length()>0)throw new JSONException("这本作品已经有章节，不能在它上面套用开局包");
  if(book.optJSONObject("draft")!=null&&!book.optJSONObject("draft").optString("text").trim().isEmpty())throw new JSONException("这本作品已经有草稿，不能在它上面套用开局包");

  book.put("intent",pack.idea).put("genre",pack.genre).put("outline",outline(pack));
  book.put("knowledge",knowledge(pack));
  JSONArray nodes=planTree(pack);
  book.put("planTree",nodes).put("plan",PlanTree.render(nodes)).put("planStale",false);
  book.put("starter",new JSONObject()
   .put("pack",pack.id).put("name",pack.name)
   .put("openings",array(pack.openings)).put("seeds",array(pack.seeds))
   .put("appliedAt",StoryHistory.now()));
  GuidedStory.propose(book,skeleton(pack),"author");
  Knowledge.validate(book);
  PlanTree.validate(book);
 }

 static JSONObject skeleton(Pack pack)throws JSONException{
  JSONObject out=new JSONObject();
  for(int i=0;i<GuidedStory.KEYS.length;i++)out.put(GuidedStory.KEYS[i],pack.skeleton[i]);
  return out;
 }

 static JSONObject knowledge(Pack pack)throws JSONException{
  JSONArray entries=new JSONArray();int n=0;
  for(Cast c:pack.cast){
   entries.put(new JSONObject()
    .put("id","pack-c"+(n++)).put("kind","character").put("name",c.name).put("details",c.details)
    .put("enabled",true).put("stale",false)
    .put("sourceChapterId","").put("sourceChapterIndex",-1).put("sourceFingerprint","")
    .put("updatedAt",StoryHistory.now())
    .put("dynamicStatus","active")
    .put("aliases",array(c.aliases))
    .put("faction",c.faction).put("relations",c.relations).put("voice",c.voice));
  }
  for(World w:pack.world){
   entries.put(new JSONObject()
    .put("id","pack-w"+(n++)).put("kind",w.kind).put("name",w.name).put("details",w.details)
    .put("enabled",true).put("stale",false)
    .put("sourceChapterId","").put("sourceChapterIndex",-1).put("sourceFingerprint","")
    .put("updatedAt",StoryHistory.now()));
  }
  return new JSONObject().put("version",1).put("entries",entries);
 }

 static JSONArray planTree(Pack pack)throws JSONException{
  JSONArray out=new JSONArray();
  String volumeId="pack-volume",arcId="pack-arc";
  out.put(new JSONObject().put("id",volumeId).put("kind","volume").put("title",pack.volume).put("parentId",""));
  out.put(new JSONObject().put("id",arcId).put("kind","arc").put("title",pack.arc).put("parentId",volumeId));
  for(int i=0;i<pack.chapters.length;i++){
   Chapter c=pack.chapters[i];
   out.put(new JSONObject()
    .put("id","pack-ch"+(i+1)).put("kind","chapter").put("title",c.title).put("parentId",arcId)
    .put("chapterNumber",i+1).put("goal",c.goal).put("details",c.details)
    .put("place",c.place).put("hook",c.hook).put("targetWords",2600));
  }
  return out;
 }

 static String outline(Pack pack){
  StringBuilder out=new StringBuilder();
  out.append("《").append(pack.title).append("》").append(pack.genre.isEmpty()?"":"　"+pack.genre).append('\n');
  out.append(pack.idea).append("\n\n");
  out.append(pack.volume).append("　").append(pack.arc).append("\n\n");
  for(int i=0;i<pack.chapters.length;i++)out.append("第").append(i+1).append("章　").append(pack.chapters[i].title).append("　—　").append(pack.chapters[i].goal).append('\n');
  return out.toString();
 }

 /**
  * Lays the pack's opening lines and sensory seeds into {@code book.starter} so the writing screen
  * can offer them as concrete starting points instead of a blank page.
  */
 static String starterSummary(JSONObject book){
  JSONObject starter=book==null?null:book.optJSONObject("starter");
  if(starter==null)return "";
  JSONArray openings=starter.optJSONArray("openings");
  return openings==null||openings.length()==0?"":openings.optString(0);
 }

 /* ---------- loading ---------- */

 /** Built-in packs from assets plus the author's own imported packs from internal storage. */
 static List<Pack> load(Context context){
  List<Pack> packs=new ArrayList<>();
  for(String raw:assetFiles(context))add(packs,"builtin",raw);
  File directory=userDirectory(context);
  File[] files=directory.listFiles();
  if(files!=null){
   Arrays.sort(files);
   for(File file:files){
    String name=file.getName();
    if(!name.endsWith(".json"))continue;
    try{add(packs,"user",read(file));}catch(Exception ignored){/* a broken user file must not hide the rest */}
   }
  }
  return packs;
 }

 static List<Pack> loadBuiltin(Context context){
  List<Pack> packs=new ArrayList<>();
  for(String raw:assetFiles(context))add(packs,"builtin",raw);
  return packs;
 }

 private static void add(List<Pack> packs,String source,String raw){
  try{packs.add(parse(source,raw));}catch(Exception ignored){/* invalid asset is skipped, never fatal */}
 }

 /** Parses one pack the author pasted or imported. Throws with a readable reason on bad input. */
 static Pack importFrom(String raw)throws JSONException{
  Pack pack=parse("user",raw);
  if(pack.id.isEmpty())throw new JSONException("开局包缺少 id");
  return pack;
 }

 static void saveUser(Context context,Pack pack)throws Exception{
  File directory=userDirectory(context);
  if(!directory.exists()&&!directory.mkdirs())throw new IOException("无法创建开局包目录");
  File target=new File(directory,pack.id+".json");
  try(java.io.FileOutputStream out=new java.io.FileOutputStream(target)){
   out.write(pack.raw.getBytes(StandardCharsets.UTF_8));
   out.flush();
  }
 }

 static void deleteUser(Context context,String id)throws Exception{
  File target=new File(userDirectory(context),id+".json");
  if(target.exists()&&!target.delete())throw new IOException("无法删除开局包");
 }

 private static File userDirectory(Context context){return new File(context.getFilesDir(),"packs");}

 private static String[] assetFiles(Context context){
  List<String> out=new ArrayList<>();
  try{
   String[] names=context.getAssets().list("packs");
   if(names==null)return new String[0];
   Arrays.sort(names);
   for(String name:names){
    if(!name.endsWith(".json"))continue;
    out.add(readAsset(context,"packs/"+name));
   }
  }catch(IOException ignored){/* no assets bundled */}
  return out.toArray(new String[0]);
 }

 private static String readAsset(Context context,String path)throws IOException{
  try(InputStream in=context.getAssets().open(path)){
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   byte[] buffer=new byte[8192];int n;
   while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
   return out.toString(StandardCharsets.UTF_8.name());
  }
 }

 private static String read(File file)throws IOException{
  try(InputStream in=new java.io.FileInputStream(file)){
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   byte[] buffer=new byte[8192];int n;
   while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
   return out.toString(StandardCharsets.UTF_8.name());
  }
 }

 /** Minimal valid pack, shown in the import dialog so the format is discoverable. */
 static String sample(){
  return "{\n"
   +"  \"id\": \"my-pack\",\n"
   +"  \"name\": \"我的题材\",\n"
   +"  \"note\": \"一句话说明\",\n"
   +"  \"title\": \"示例书名\",\n"
   +"  \"idea\": \"一句话故事想法\",\n"
   +"  \"genre\": \"都市\",\n"
   +"  \"volume\": \"第一卷\",\n"
   +"  \"arc\": \"主线\",\n"
   +"  \"skeleton\": {\"core\":\"核心设定\",\"hero\":\"主角\",\"obstacle\":\"阻碍\",\"opening\":\"开场\",\"firstThree\":\"前三章\",\"rules\":\"写作铁律\"},\n"
   +"  \"cast\": [{\"name\":\"张三\",\"aliases\":[\"小三\"],\"faction\":\"阵营\",\"relations\":\"关系\",\"voice\":\"说话习惯\",\"details\":\"人物设定\"}],\n"
   +"  \"world\": [{\"kind\":\"static\",\"name\":\"铁律名\",\"details\":\"内容\"}],\n"
   +"  \"chapters\": [{\"title\":\"第一章\",\"goal\":\"本章目标\",\"details\":\"冲突与变化\",\"place\":\"地点\",\"hook\":\"章末钩子\"}],\n"
   +"  \"openings\": [\"一句开场\"],\n"
   +"  \"seeds\": [\"一个感官细节\"]\n"
   +"}";
 }

 /** Keeps the raw text so an imported pack can be re-saved verbatim. */
 static String rawOf(Pack pack){return pack==null?"":pack.raw;}

 private StoryPack(){}
}
