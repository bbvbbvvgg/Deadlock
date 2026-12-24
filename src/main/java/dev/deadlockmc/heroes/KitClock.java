package dev.deadlockmc.heroes;
/** Per round, per hero. Monotonic server ticks; charges regenerate sequentially. */
public final class KitClock {
 private final int[] rank=new int[4],spent=new int[4];private final long[] recharge=new long[4],lock=new long[4];
 public static boolean slot(int s){return s>=0&&s<4;}
 public int rank(int s){return slot(s)?rank[s]:0;}
 public int nextPrice(int s){return !slot(s)||rank[s]>=3?-1:new int[]{1,2,5}[rank[s]];}
 public boolean promote(int s){if(nextPrice(s)<0)return false;rank[s]++;return true;}
 private void advance(int s,long now,int cd){while(spent[s]>0&&now>=recharge[s]){spent[s]--;recharge[s]=spent[s]>0?recharge[s]+cd:0;}}
 public boolean ready(int s,long now,int cap,int cd){if(!slot(s)||cap<1||cd<1)return false;advance(s,now,cd);return spent[s]<cap&&now>=lock[s];}
 public boolean consume(int s,long now,int cap,int cd,int lockTicks){if(!ready(s,now,cap,cd))return false;if(spent[s]++==0)recharge[s]=now+cd;lock[s]=now+Math.max(1,lockTicks);return true;}
 public void reset(int s){for(int i=0;i<4;i++)if(i==s||s==-1){spent[i]=0;recharge[i]=0;lock[i]=0;}}
 public void shorten(int s,long now,int factor){if(slot(s)&&spent[s]>0&&factor>1)recharge[s]=now+Math.max(1,(recharge[s]-now)/factor);}
 public long waitTicks(int s,long now,int cap,int cd){if(!slot(s))return 0;advance(s,now,cd);return Math.max(0,Math.max(lock[s],spent[s]>=cap?recharge[s]:0)-now);}
 public int charges(int s,long now,int cap,int cd){advance(s,now,cd);return Math.max(0,cap-spent[s]);}
}
