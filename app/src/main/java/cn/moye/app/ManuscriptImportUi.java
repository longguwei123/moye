package cn.moye.app;

import org.json.*;

/** Pure lossless book builder for imported manuscripts (no Android UI dependencies). */
final class ManuscriptImportUi {
 private ManuscriptImportUi(){}

 static JSONObject book(
  ManuscriptImport.Result source,
  String title,
  String fileName,
  String bookId,
  String importedAt,
  String preambleTitle,
  String singleTitle
 ) throws JSONException {
  String cleanTitle = title == null || title.trim().isEmpty() ? singleTitle : title.trim();
  JSONArray chapters = new JSONArray();
  for (int i = 0; i < source.chapters.size(); i++) {
   ManuscriptImport.Chapter ch = source.chapters.get(i);
   String chapterTitle = ch.title != null && !ch.title.isEmpty()
    ? ch.title
    : (ch.kind == ManuscriptImport.Kind.PREAMBLE ? preambleTitle : singleTitle);
   chapters.put(new JSONObject()
    .put("id", StoryHistory.id())
    .put("title", chapterTitle)
    .put("text", ch.text)
    .put("importSourceHeading", ch.heading)
    .put("instruction", "")
    .put("confirmedAt", importedAt));
  }
  JSONObject meta = new JSONObject()
   .put("fileName", fileName == null ? "" : fileName)
   .put("encoding", source.decoded.encoding.name())
   .put("sourceHash", source.decoded.sourceHash)
   .put("prefix", source.prefix)
   .put("characters", source.characters)
   .put("importedAt", importedAt);
  JSONObject book = new JSONObject()
   .put("id", bookId)
   .put("title", cleanTitle)
   .put("intent", "从外部文稿导入（共 " + chapters.length() + " 章）")
   .put("chapters", chapters)
   .put("manuscriptImport", meta);
  WritingStyle.save(book, WritingStyle.defaults());
  StoryHistory.initialize(book);
  StoryState.initialize(book);
  StoryHistory.sync(book);
  return book;
 }
}
