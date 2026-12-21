package cn.moye.app;

import java.util.function.Consumer;

/** Page-scoped presentation subscription; persistence remains owned by MainActivity. */
final class EditorSaveFeedback {
 enum State { SAVED,SAVING,FAILED }
 private State state=State.SAVED;
 private Consumer<State> listener;
 State state(){return state;}
 void bind(Consumer<State> next){listener=next;if(next!=null)next.accept(state);}
 void clear(){listener=null;}
 void update(boolean saved,String error){
  state=saved?State.SAVED:error==null||error.isEmpty()?State.SAVING:State.FAILED;
  // Notify even when the state repeats: the displayed word count may have changed.
  if(listener!=null)listener.accept(state);
 }
}
