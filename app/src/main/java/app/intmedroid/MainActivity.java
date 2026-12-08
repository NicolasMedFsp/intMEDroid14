package app.intmedroid;
import android.app.*;
import android.os.*;
import java.lang.Process;
import android.net.Uri;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.*;


public final class MainActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Book> library=new LinkedHashMap<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final AtomicReference<Process> active=new AtomicReference<>();
    private volatile int generation;

    private Chats chats;
    private long chat,start;
    private boolean light,busy;
    private LinearLayout root,history;
    private TextView status,output;
    private EditText input;
    private Button send,profile;
    private ScrollView scroll;
    private int mode=1;
    private final String[] modes={"Fast","Balanced","Deep","Sources only"};
    private File books(){return new File(getFilesDir(),"books");}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextIsSelectable(true);v.setTextColor(light?Color.BLACK:Color.WHITE);v.setPadding(dp(5),dp(4),dp(5),dp(4));return v;}
    private LinearLayout col(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);return box;}
    private Button button(LinearLayout row,String s,Runnable fn){Button b=new Button(this);b.setText(s);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->fn.run());return b;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);light=getPreferences(0).getBoolean("light",false);mode=getPreferences(0).getInt("mode",1);
        setTheme(light?android.R.style.Theme_Material_Light_NoActionBar:android.R.style.Theme_Material_NoActionBar);
        chats=new Chats(this);File[] dirs=books().listFiles();if(dirs!=null)for(File dir:dirs)if(dir.getName().matches("[a-f0-9]{64}"))try{Book b=new Book(dir);library.put(b.key,b);}catch(Exception ignored){}
        try(Cursor c=chats.getReadableDatabase().rawQuery("select id from chats order by id desc",null)){
            chat=c.moveToFirst()?c.getLong(0):chats.create();long last=getPreferences(0).getLong("chat",chat);do{if(c.getCount()>0&&c.getLong(0)==last)chat=last;}while(c.moveToNext());
        }
        root=col();root.setBackgroundColor(light?Color.WHITE:Color.BLACK);root.setPadding(dp(8),dp(4),dp(8),0);setContentView(root);
        ImageView logo=new ImageView(this);logo.setImageResource(getResources().getIdentifier("brand","drawable",getPackageName()));root.addView(logo,new LinearLayout.LayoutParams(-1,dp(42)));
        LinearLayout row=new LinearLayout(this);root.addView(row);button(row,"Chats",this::chatMenu);button(row,"Library",this::bookMenu);profile=button(row,modes[mode],this::settings);
        status=label("",13);root.addView(status);scroll=new ScrollView(this);history=col();scroll.addView(history);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        input=new EditText(this);input.setMaxLines(3);input.setHint("Ask a question in English");root.addView(input);
        row=new LinearLayout(this);root.addView(row);send=button(row,"Ask",()->{if(busy)stop();else submit();});restore();prepareIncluded();
    }
    private void prepareIncluded(){
        send.setEnabled(false);status.setText("Preparing Harrison…");
        worker.execute(()->{try{Book book=Book.bundled(getApplicationContext());runOnUiThread(()->{if(isDestroyed())return;library.put(book.key,book);send.setEnabled(true);status.setText("Harrison is available offline");});}
        catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;status.setText("Could not prepare Harrison. Check available storage.");send.setEnabled(true);send.setText("Retry");send.setOnClickListener(v->{send.setText("Ask");send.setOnClickListener(x->{if(busy)stop();else submit();});prepareIncluded();});});}});
    }
    private void restore(){
        history.removeAllViews();getPreferences(0).edit().putLong("chat",chat).apply();
        try(Cursor c=chats.getReadableDatabase().rawQuery("select q,a,refs from turns where chat=? order by id",new String[]{""+chat})){
            while(c.moveToNext())try{turn(c.getString(0),c.getString(1),new JSONArray(c.getString(2)));}catch(JSONException ignored){}
        }
        status.setText(library.isEmpty()?"Offline · import a book in Library":"Offline · reference lookup");scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void turn(String q,String a,JSONArray refs){history.addView(label(q,20));output=label(a,17);answerText(output,a,refs);history.addView(output);
        Button b=new Button(this);b.setAllCaps(false);b.setText("Sources ("+refs.length()+")");if(refs.length()>0){history.addView(b);b.setOnClickListener(v->sources(refs));}}
    private void answerText(TextView view,String value,JSONArray refs){
        android.text.SpannableString styled=new android.text.SpannableString(value);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\[(\\d{1,2})\\]").matcher(value);
        while(m.find()){
            int id=Integer.parseInt(m.group(1))-1;if(id<0||id>=refs.length())continue;
            styled.setSpan(new android.text.style.ClickableSpan(){public void onClick(View v){sourceDetail(refs.optJSONObject(id));}},m.start(),m.end(),33);
        }
        view.setText(styled);view.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
    }
    private void sources(JSONArray refs){
        String[] titles=new String[refs.length()];for(int i=0;i<titles.length;i++){JSONObject r=refs.optJSONObject(i);titles[i]="["+(i+1)+"] "+r.optString("chapter")+" · PDF "+r.optInt("page");}
        new AlertDialog.Builder(this).setTitle("Original passages").setItems(titles,(d,i)->sourceDetail(refs.optJSONObject(i))).show();
    }
    private void sourceDetail(JSONObject r){
            Book b=library.get(r.optString("key"));
            AlertDialog.Builder detail=new AlertDialog.Builder(this).setTitle(r.optString("book")+" · PDF "+r.optInt("page")).setMessage(r.optString("section")+"\n\n"+r.optString("body")+"\n\nPassage "+r.optLong("id")).setNegativeButton("Close",null);
            if(b!=null&&(b.key.equals(Book.INCLUDED)||new File(b.dir,"book.pdf").isFile()))detail.setPositiveButton("Open page",(x,y)->startActivity(new Intent(this,PageActivity.class).putExtra("key",b.key).putExtra("title",b.title).putExtra("page",r.optInt("page"))));detail.show();
    }
    private void chatMenu(){
        List<Long> ids=new ArrayList<>();List<String> names=new ArrayList<>();
        try(Cursor c=chats.getReadableDatabase().rawQuery("select id,title from chats order by id desc",null)){while(c.moveToNext()){ids.add(c.getLong(0));names.add("Nuevo chat".equals(c.getString(1))?"New chat":c.getString(1));}}
        new AlertDialog.Builder(this).setTitle("Chats · "+ids.size()+"/5").setItems(names.toArray(new String[0]),(d,i)->{stop();chat=ids.get(i);restore();})
        .setPositiveButton("New",(d,i)->{stop();chat=chats.create();restore();}).setNegativeButton("Delete current chat",(d,i)->new AlertDialog.Builder(this).setMessage("Delete this chat and its messages?").setPositiveButton("Delete",(x,y)->{
            stop();chats.getWritableDatabase().delete("chats","id=?",new String[]{""+chat});try(Cursor c=chats.getReadableDatabase().rawQuery("select id from chats order by id desc limit 1",null)){chat=c.moveToFirst()?c.getLong(0):chats.create();}restore();}).setNegativeButton("Cancel",null).show()).show();
    }
    private volatile boolean audit=false;
    private final StringBuilder trace=new StringBuilder();
    private synchronized void logStage(int id,String stage,String value){
        if(!audit||id!=generation)return;
        if(trace.length()+value.length()<75000)trace.append(stage).append(" · ").append(value).append("\n\n");
    }
    private synchronized void diagnostic(){
        new AlertDialog.Builder(this).setTitle("Local diagnostics for the last question")
            .setMessage(trace.length()==0?"Enable to keep the next question and its processing steps in memory while this chat is open.":trace.toString())
            .setPositiveButton(audit?"Disable and clear":"Enable",(d,i)->{synchronized(this){audit=!audit;trace.setLength(0);}}).setNegativeButton("Close",null).show();
    }
    private void settings(){
        new AlertDialog.Builder(this).setTitle("Profile · CURE-MED 1.5B").setSingleChoiceItems(modes,mode,(d,i)->{mode=i;getPreferences(0).edit().putInt("mode",i).apply();profile.setText(modes[i]);d.dismiss();})
        .setNegativeButton("Diagnostics",(d,i)->diagnostic()).setNeutralButton("Change theme",(d,i)->{getPreferences(0).edit().putBoolean("light",!light).apply();recreate();}).show();
    }
    private void bookMenu(){
        Book[] list=library.values().toArray(new Book[0]);String[] names=new String[list.length];boolean[] enabled=new boolean[list.length];long storage=0;
        for(int i=0;i<list.length;i++){names[i]=list[i].title;enabled[i]=getPreferences(0).getBoolean(list[i].key,true);for(String f:new String[]{"index.db","book.pdf"})storage+=new File(list[i].dir,f).length();}
        new AlertDialog.Builder(this).setTitle("Library · "+(storage/1000000)+" MB").setMultiChoiceItems(names,enabled,(d,i,on)->getPreferences(0).edit().putBoolean(list[i].key,on).apply())
        .setPositiveButton("Import",(d,i)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),7))
        .setNegativeButton("Close",null).setNeutralButton("Delete",(d,i)->new AlertDialog.Builder(this).setTitle("Delete local file").setItems(names,(x,k)->new AlertDialog.Builder(this).setMessage("Remove "+names[k]+" from this device?").setPositiveButton("Delete",(e,n)->{if(list[k].key.equals(Book.INCLUDED)){status.setText("Harrison is included in the app");return;}stop();Book b=list[k];library.remove(b.key);worker.execute(()->Book.remove(b.dir));}).setNegativeButton("Cancel",null).show()).show()).show();
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;
        if(req!=7)return;
        stop();status.setText("Checking and installing book…");worker.execute(()->{try{Book b=Book.install(books(),getContentResolver().openInputStream(data.getData()));runOnUiThread(()->{if(isDestroyed())return;library.put(b.key,b);status.setText("Available offline · "+b.title);});}catch(Exception e){runOnUiThread(()->status.setText("Could not import package: "+e.getMessage()));}});
    }
    private boolean current(int id){return id==generation&&!isDestroyed();}
    private void ui(int id,Runnable r){runOnUiThread(()->{if(current(id))r.run();});}
    private void stop(){synchronized(this){trace.setLength(0);}generation++;Process c=active.get();if(c!=null)c.destroyForcibly();if(busy){status.setText("Search stopped");busy=false;send.setText("Ask");}}
    private void submit(){
        String q=input.getText().toString().trim();if(q.isEmpty())return;
        List<Book> books=new ArrayList<>();for(Book b:library.values())if(getPreferences(0).getBoolean(b.key,true))books.add(b);
        if(books.isEmpty()){bookMenu();return;}
        Query plan=new Query(q,chats.topic(chat));if(plan.ambiguous){status.setText("Please spell out CAD in your question.");return;}
        int id=++generation,chosen=mode;long session=chat;start=android.os.SystemClock.elapsedRealtime();busy=true;send.setText("Stop");status.setText("Searching for passages…");input.setText("");
        synchronized(this){trace.setLength(0);}logStage(id,"question",q);logStage(id,"topic / intent / profile",plan.topic+" / "+plan.aspect+" / "+modes[chosen]);
        worker.execute(()->{
            JSONArray refs=new JSONArray();
            try{
                int limit=chosen==0?2:chosen==2?6:4;
                collect(books,plan,limit,refs);
                if(!current(id))return;
                StringBuilder original=new StringBuilder();for(int i=0;i<refs.length();i++)original.append(refs.getJSONObject(i).getString("body")).append(" [").append(i+1).append("]\n\n");
                ui(id,()->{turn(q,"",refs);scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
                String answer;
                if(refs.length()==0)answer="Insufficient evidence in the selected books.";
                else if(chosen==3)answer=("Original passages")+"\n\n"+original;
                else if(lowMemory())answer="Not enough memory for CURE-MED. You can read the passages in Sources.";
                else{
                    ui(id,()->status.setText("Reading source passages with CURE-MED…"));
                    try{
                        answer=CureReader.answer(this, plan, refs, chosen, active, ()->current(id));
                        if(plan.narrative && !answer.startsWith("Insufficient"))answer="Related evidence from the selected sources:\n\n"+answer;
                    }catch(Exception e){answer="Local model unavailable. Open Sources to read the original passages.";logStage(id,"model error",e.toString());}
                }
                logStage(id,"selected sources",refs.toString());logStage(id,"final response",answer);final String result=answer;ui(id,()->{chats.save(session,q,result,refs.toString(),refs.length()>0?plan.topic:chats.topic(session));answerText(output,result,refs);busy=false;send.setText("Ask");status.setText("Offline · "+((android.os.SystemClock.elapsedRealtime()-start)/1000)+" s");});
            }catch(Exception e){ui(id,()->{busy=false;send.setText("Ask");status.setText("Search interrupted: "+e.getMessage());});}
        });
    }
    private void collect(List<Book> books,Query plan,int limit,JSONArray hits)throws Exception{
        List<JSONArray> results=new ArrayList<>();
        for(Book b:books)results.add(Search.run(b,plan,limit));
        for(int i=0;i<limit;i++)for(JSONArray group:results)if(i<group.length()&&hits.length()<limit)hits.put(group.get(i));
    }
    private boolean lowMemory(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);return m.lowMemory||m.availMem<1150000000L;}
    @Override protected void onDestroy(){stop();worker.shutdown();chats.close();super.onDestroy();}
}

