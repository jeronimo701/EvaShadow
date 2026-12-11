package ru.nanospora.evashadow2;

/** Prevents the assistant and the dictation overlay recording at the same time. */
final class MicLease {
 private static Object active;
 private MicLease(){}
 static synchronized boolean acquire(Object owner){
  if(owner==null || active!=null)return false;
  active=owner;return true;
 }
 static synchronized boolean busy(){return active!=null;}
 static synchronized void release(Object owner){if(active==owner)active=null;}
}
