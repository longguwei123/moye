package cn.moye.app;

import java.util.concurrent.*;

/** One ordered writer per process. A barrier cannot be overtaken by an older input snapshot. */
final class PersistenceQueue implements AutoCloseable {
 static final PersistenceQueue SHARED=new PersistenceQueue();
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ThreadLocal<Boolean> inside=new ThreadLocal<>();
 <T> Future<T> submit(Callable<T> action){return worker.submit(()->{inside.set(true);try{return action.call();}finally{inside.remove();}});}
 <T> T call(Callable<T> action)throws Exception{
  if(Boolean.TRUE.equals(inside.get()))return action.call();
  try{return submit(action).get();}catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IllegalStateException(cause);}catch(InterruptedException e){Thread.currentThread().interrupt();throw e;}
 }
 void barrier()throws Exception{call(()->null);}
 @Override public void close(){worker.shutdown();}
}
