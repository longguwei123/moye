package cn.moye.app;
import android.content.Context;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
final class Vault {
 private final Context context;
 Vault(Context c){context=c;}
 private SecretKey key() throws Exception {
  KeyStore s=KeyStore.getInstance("AndroidKeyStore");s.load(null);
  if(!s.containsAlias("moye.api")){KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder("moye.api",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();}
  return (SecretKey)s.getKey("moye.api",null);
 }
 void save(String role,String text)throws Exception{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());String value=Base64.encodeToString(c.getIV(),2)+":"+Base64.encodeToString(c.doFinal(text.getBytes("UTF-8")),2);if(!context.getSharedPreferences("vault",0).edit().putString(role,value).commit())throw new Exception("密钥保存失败");}
 String read(String role)throws Exception{String v=context.getSharedPreferences("vault",0).getString(role,"");if(v.isEmpty())return "";String[] p=v.split(":");Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p[0],2)));return new String(c.doFinal(Base64.decode(p[1],2)),"UTF-8");}
}
