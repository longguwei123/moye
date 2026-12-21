package cn.moye.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Device preference only; no mode-specific book or database. */
final class UserMode {
 final SharedPreferences prefs;
 UserMode(Context context){prefs=context.getSharedPreferences("moye-experience",Context.MODE_PRIVATE);}
 boolean selected(){return prefs.contains("mode");}
 boolean beginner(){return "beginner".equals(prefs.getString("mode","professional"));}
 void select(boolean beginner){prefs.edit().putString("mode",beginner?"beginner":"professional").apply();}
 boolean setupDone(){return prefs.getBoolean("setupDone",false);}
 void finishSetup(){prefs.edit().putBoolean("setupDone",true).apply();}
 int guide(){return prefs.getInt("guide",0);}
 void guide(int step){prefs.edit().putInt("guide",Math.min(4,Math.max(0,step))).apply();}
 String lastBook(){return prefs.getString("lastBook","");}
 void rememberBook(String id){prefs.edit().putString("lastBook",id).apply();}
}
