package app.intmedroid;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

final class Book {
    final File dir;
    final String key,title;
    Book(File f)throws Exception{
        dir=f;key=f.getName();title=new JSONObject(BookBundle.read(new File(f,"manifest.json"))).getString("title");
    }
    static final String INCLUDED="cf30fed7fbe852f268467d99a8b5b9bb575e7e4bffe3c85ac71dc2b7bf3ac00f";
    Book(File f,String title){this.dir=f;this.key=INCLUDED;this.title=title;}
    static synchronized Book bundled(android.content.Context context)throws IOException{
        File db=LocalFiles.copy(context,"harrison.db","harrison10-layout1-4d877006f46fd87d.db");
        return new Book(db,"Harrison’s Principles of Internal Medicine, 22nd edition");
    }
    static void remove(File dir){File[] entries=dir.listFiles();if(entries!=null)for(File f:entries)f.delete();dir.delete();}
    static Book install(File root,InputStream source)throws Exception{
        root.mkdirs();File tmp=new File(root,"stage-"+UUID.randomUUID());if(!tmp.mkdir())throw new IOException();
        try{
            String key=BookBundle.unpack(tmp,source);
            try(SQLiteDatabase db=open(tmp);android.database.Cursor c=db.rawQuery("pragma quick_check",null)){
                try(android.database.Cursor objects=db.rawQuery("select name,type,sql from sqlite_master where type in ('view','trigger') or name in ('refs','passages','headings')",null)){
                    int count=0;while(objects.moveToNext()){
                        String type=objects.getString(1),name=objects.getString(0),sql=objects.getString(2).toLowerCase(Locale.ROOT);
                        if(!"table".equals(type))throw new IOException("Unsupported package schema");
                        if(name.equals("refs")?!sql.startsWith("create table refs("):!sql.startsWith("create virtual table "+name+" using fts4("))throw new IOException("Unsupported index format");
                        count++;
                    }
                    if(count!=3)throw new IOException("Incomplete schema");
                }
                if(!c.moveToFirst()||!"ok".equals(c.getString(0)))throw new IOException("Invalid index");
                for(String sql:new String[]{"select docid,body from passages limit 1","select id,page,chapter,section from refs limit 1","select topic,aspect,start_id,end_id from headings limit 1"}){
                    try(android.database.Cursor check=db.rawQuery(sql,null)){check.moveToFirst();}
                }
            }
            File dest=new File(root,key);if(!dest.isDirectory()&&!tmp.renameTo(dest))throw new IOException("Installation failed");return new Book(dest);
        }finally{remove(tmp);}
    }
    static SQLiteDatabase open(File dir){return SQLiteDatabase.openDatabase((dir.isFile()?dir:new File(dir,"index.db")).getPath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);}
}
