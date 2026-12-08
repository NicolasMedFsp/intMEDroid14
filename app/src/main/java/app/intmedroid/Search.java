package app.intmedroid;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;
final class Search {
    static JSONArray run(Book book,Query q,int limit)throws Exception{
        JSONArray hits=new JSONArray();if(q.expression.isEmpty()||q.ambiguous)return hits;
        try(SQLiteDatabase db=Book.open(book.dir)){
            String select="select p.docid,r.page,r.chapter,r.section,p.body from passages p join refs r on r.id=p.docid ";
            if(book.key.equals(Book.INCLUDED)){
                select=select.replace("p.body from","p.body,g.block,g.x0,g.y0,g.x1,g.y1,g.raw_sha,g.col from");
                select+="join provenance g on g.id=p.docid ";
                if(!q.aspect.isEmpty())try(Cursor h=db.rawQuery("select start_id,end_id,start_page,start_col from grounded_heads where topic=? collate nocase and aspect=? collate nocase order by start_id limit 1",new String[]{q.topic,q.aspect})){
                    if(h.moveToFirst())try(Cursor c=db.rawQuery(select+"where p.docid between ? and ? and (r.page!=? or g.col=? or ?=2) order by p.docid limit 60",new String[]{""+(h.getLong(0)+1),h.getString(1),h.getString(2),h.getString(3),h.getString(3)})){read(c,hits,book,limit,q);}
                }
                if(hits.length()==0 && !q.narrative){
                    BitSet docs=null;
                    for(String w:q.expression.split(" ")){
                        BitSet term=posting(db,w);
                        if(docs==null)docs=term;else docs.and(term);
                        if(docs.isEmpty())break;
                    }
                    if(docs!=null&&!docs.isEmpty()){
                        BitSet aspect=posting(db,q.aspect.toLowerCase(Locale.ROOT));aspect.and(docs);
                        if(!aspect.isEmpty())docs=aspect;
                        // Across all matches, prefer the relevant chapter before materializing body text.
                        StringBuilder ids=new StringBuilder();
                        for(int id=docs.nextSetBit(0);id>=0;id=docs.nextSetBit(id+1)){if(ids.length()>0)ids.append(',');ids.append(id);}
                        try(Cursor c=db.rawQuery(select+"where p.docid in ("+ids+") order by case when instr(lower(r.section),?)>0 then 0 when instr(lower(r.chapter),?)>0 then 1 else 2 end,p.docid limit 80",new String[]{q.topic,q.topic})){read(c,hits,book,limit,q);}
                    }
                }
                if(hits.length()==0){
                    String ranked=RankedSearch.ids(db,q,Math.max(24,limit*10));
                    if(!ranked.isEmpty()){
                        String sql=select+"where p.docid in ("+ranked+") order by instr(?, ',' || p.docid || ',')";
                        try(Cursor c=db.rawQuery(sql,new String[]{","+ranked+","})){read(c,hits,book,limit,q);}
                    }
                }
                return hits;
            }
            if(!q.aspect.isEmpty()){
                try(Cursor h=db.rawQuery("select start_id,end_id from headings where headings match ? and lower(topic)=? limit 1",new String[]{q.expression+" "+q.aspect,q.topic})){
                    if(h.moveToFirst())try(Cursor c=db.rawQuery(select+"where p.docid between ? and ? order by p.docid limit 60",new String[]{""+(h.getLong(0)+1),h.getString(1)})){
                        read(c,hits,book,limit,q);
                    }
                }
            }
            if(hits.length()==0){
                String phrase=q.expression+(q.aspect.isEmpty()?"":" "+q.aspect.toLowerCase(Locale.ROOT));
                for(String expr:new String[]{phrase,q.expression}){
                    if(hits.length()>0)break;
                    String sql=select+"where passages match ? order by case when instr(lower(r.section),?)>0 then 0 when instr(lower(r.chapter),?)>0 then 1 else 2 end,p.docid limit 80";
                    try(Cursor c=db.rawQuery(sql,new String[]{expr,q.topic,q.topic})){read(c,hits,book,limit,q);}
                }
            }
        }
        return hits;
    }
    static BitSet posting(SQLiteDatabase db,String word){
        BitSet found=new BitSet();
        try(Cursor c=db.rawQuery("select posting from terms where word=?",new String[]{word})){
            if(c.moveToFirst()){
                int id=0,value=0,shift=0;
                for(byte item:c.getBlob(0)){int x=item&255;value|=(x&127)<<shift;
                    if(x<128){id+=value;found.set(id);value=0;shift=0;}else shift+=7;}
            }
        }
        return found;
    }
    static void read(Cursor c,JSONArray hits,Book book,int limit,Query q)throws Exception{
        Set<String> seen=new HashSet<>();
        List<JSONObject> pool=new ArrayList<>();
        while(c.moveToNext()){
            String body=c.getString(4);if(body.length()<55||Writer.corrupt(body)||"index".equalsIgnoreCase(c.getString(2))||!seen.add(body))continue;
            String b=Query.norm(body),chapter=Query.norm(c.getString(2));
            int score=q.narrative? -pool.size():0;
            if(b.contains(q.topic))score+=3;
            if(b.startsWith(q.topic))score+=3;
            if(chapter.equals(q.topic)||chapter.endsWith(" "+q.topic))score+=4;
            if(q.aspect.equals("TREATMENT")){
                if(b.matches(".*(therapy of|therapy for|treatment of|management of|treating|treated with).*"))score+=5;
                if(b.startsWith("diagnostic approach")||b.startsWith("laboratory investigation"))score-=8;
            }
            if(q.aspect.equals("TABLE") && b.startsWith("table "))score+=8;
            if(!Character.isUpperCase(body.charAt(0)))score-=4;
            JSONObject r=new JSONObject();r.put("id",c.getLong(0));r.put("page",c.getInt(1));r.put("chapter",c.getString(2));r.put("section",c.getString(3));r.put("body",body);r.put("book",book.title);r.put("key",book.key);r.put("rank",score);
            if(c.getColumnCount()>5){
                r.put("block",c.getInt(5));r.put("bbox",new JSONArray().put(c.getDouble(6)).put(c.getDouble(7)).put(c.getDouble(8)).put(c.getDouble(9)));
                r.put("extracted_sha256",c.getString(10));r.put("column",c.getInt(11));
            }
            pool.add(r);
        }
        pool.sort((a,b)->Integer.compare(b.optInt("rank"),a.optInt("rank")));
        for(JSONObject r:pool){hits.put(r);if(hits.length()>=limit)break;}
    }
}
