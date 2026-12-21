package cn.moye.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;

public class PersistenceQueueTest {
 @Test public void mutationBarrierFollowsPendingSnapshot()throws Exception{
  try(PersistenceQueue queue=new PersistenceQueue()){CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);List<String> disk=Collections.synchronizedList(new ArrayList<>());
   Future<?> old=queue.submit(()->{entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));disk.add("old input");return null;});assertTrue(entered.await(3,TimeUnit.SECONDS));Future<?> fresh=queue.submit(()->{disk.add("new transaction");return null;});release.countDown();old.get(3,TimeUnit.SECONDS);fresh.get(3,TimeUnit.SECONDS);queue.barrier();assertEquals(Arrays.asList("old input","new transaction"),disk);
  }
 }
 @Test public void failedSaveDoesNotKillWriterOrAcknowledgeSuccess()throws Exception{
  try(PersistenceQueue queue=new PersistenceQueue()){try{queue.call(()->{throw new java.io.IOException("disk full");});fail();}catch(java.io.IOException expected){assertEquals("disk full",expected.getMessage());}assertEquals("recovered",queue.call(()->"recovered"));}
 }
 @Test public void barrierWaitsForLastAcceptedWrite()throws Exception{
  try(PersistenceQueue queue=new PersistenceQueue()){List<Integer> disk=new ArrayList<>();for(int i=0;i<25;i++){final int value=i;queue.submit(()->{disk.add(value);return null;});}queue.barrier();assertEquals(25,disk.size());assertEquals(Integer.valueOf(24),disk.get(24));}
 }
 @Test public void nestedExportBarrierDoesNotDeadlock()throws Exception{
  try(PersistenceQueue queue=new PersistenceQueue()){assertEquals("snapshot",queue.submit(()->queue.call(()->"snapshot")).get(3,TimeUnit.SECONDS));}
 }
}
