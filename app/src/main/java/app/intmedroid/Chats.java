package app.intmedroid;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
final class Chats extends SQLiteOpenHelper{
    Chats(Context c){super(c,"study-chats.db",null,1);}
    public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("create table chats(id integer primary key autoincrement, title text not null default 'New chat',topic text not null default '')");
        db.execSQL("create table turns(id integer primary key,chat integer not null references chats(id) on delete cascade,q text not null,a text not null,refs text not null)");
    }
    public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException();}
    long create(){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{long id=db.compileStatement("insert into chats(title) values('New chat')").executeInsert();
            db.execSQL("delete from chats where id not in(select id from chats order by id desc limit 5)");
            db.setTransactionSuccessful();return id;
        }finally{db.endTransaction();}
    }
    void save(long chat,String q,String answer,String refs,String topic){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{db.execSQL("insert into turns(chat,q,a,refs) values(?,?,?,?)",new Object[]{chat,q,answer,refs});
            db.execSQL("update chats set topic=?,title=case when title in ('New chat','Nuevo chat') then substr(?,1,48) else title end where id=?",new Object[]{topic,q,chat});db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    String topic(long chat){try(Cursor c=getReadableDatabase().rawQuery("select topic from chats where id=?",new String[]{""+chat})){return c.moveToFirst()?c.getString(0):"";}}
}
