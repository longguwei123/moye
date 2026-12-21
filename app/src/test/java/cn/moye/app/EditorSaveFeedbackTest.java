package cn.moye.app;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class EditorSaveFeedbackTest {
 @Test public void completedSaveRefreshesVisibleStatusWithoutAnotherKeystroke(){
  EditorSaveFeedback feedback=new EditorSaveFeedback();List<EditorSaveFeedback.State> displayed=new ArrayList<>();feedback.bind(displayed::add);
  feedback.update(false,"");feedback.update(true,"");
  assertEquals(Arrays.asList(EditorSaveFeedback.State.SAVED,EditorSaveFeedback.State.SAVING,EditorSaveFeedback.State.SAVED),displayed);
 }
 @Test public void repeatedPendingEventsRefreshWordCountAndFailureCanRecover(){
  EditorSaveFeedback feedback=new EditorSaveFeedback();int[] words={10};List<String> displayed=new ArrayList<>();feedback.bind(state->displayed.add(words[0]+":"+state));feedback.update(false,"");words[0]=46;feedback.update(false,"");feedback.update(false,"disk full");feedback.update(true,"");
  assertEquals(Arrays.asList("10:SAVED","10:SAVING","46:SAVING","46:FAILED","46:SAVED"),displayed);
 }
 @Test public void pageSwitchUnsubscribesOldViewAndNewViewReceivesCurrentStatus(){
  EditorSaveFeedback feedback=new EditorSaveFeedback();List<EditorSaveFeedback.State> oldPage=new ArrayList<>(),newPage=new ArrayList<>();feedback.bind(oldPage::add);feedback.update(false,"");feedback.clear();feedback.update(true,"");feedback.bind(newPage::add);feedback.update(false,"write failed");
  assertEquals(Arrays.asList(EditorSaveFeedback.State.SAVED,EditorSaveFeedback.State.SAVING),oldPage);assertEquals(Arrays.asList(EditorSaveFeedback.State.SAVED,EditorSaveFeedback.State.FAILED),newPage);
 }
}
