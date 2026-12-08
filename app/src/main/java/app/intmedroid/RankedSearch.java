package app.intmedroid;

import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Binary-term inverse document frequency, evaluated on the full clinical narrative. */
final class RankedSearch {
    private static final Set<String> narrative=new HashSet<>(Arrays.asList(
        ("a an the this that is was are were be been being for from into to of or and as at by on his her their "+
         "patient patients man woman male female aged age years year old who which following likely most "+
         "with without not no answer correct statement case presents presented presenting department emergency "+
         "been had has have history comes consultation about shows showed what would can should could "+
         "del los las que con una uno por como para sus tiene paciente anos presenta cual").split(" ")));
    static boolean informative(String term){return term.length()>1 && !narrative.contains(term) && !term.matches("[0-9]+");}
    static String ids(SQLiteDatabase db,Query query,int budget){
        Map<Integer,Double> scores=new HashMap<>();
        Map<Integer,Integer> matches=new HashMap<>();
        int known=0;
        for(String term:query.expression.split(" ")){
            if(!informative(term))continue;
            BitSet docs=Search.posting(db,term);
            int frequency=docs.cardinality();
            if(frequency==0 || frequency>35000)continue;
            known++;
            double weight=Math.log1p((126935.0-frequency+0.5)/(frequency+0.5));
            for(int id=docs.nextSetBit(0);id>=0;id=docs.nextSetBit(id+1)){
                scores.put(id,scores.getOrDefault(id,0.0)+weight);
                matches.put(id,matches.getOrDefault(id,0)+1);
            }
        }
        int minimum=known<3?known:Math.max(2,(int)Math.ceil(Math.sqrt(known)/2));
        // A multi-concept narrative must have corroboration from more than one term.
        if(known==0 || (query.narrative && known<2))return "";
        Comparator<Integer> best=(a,b)->{
            int c=Double.compare(scores.get(b),scores.get(a));
            return c!=0?c:Integer.compare(a,b);
        };
        PriorityQueue<Integer> top=new PriorityQueue<>(budget,best.reversed());
        for(int id:scores.keySet()){
            if(matches.get(id)<minimum)continue;
            top.add(id);if(top.size()>budget)top.poll();
        }
        List<Integer> ranked=new ArrayList<>(top);ranked.sort(best);
        List<String> ids=new ArrayList<>();for(int id:ranked)ids.add(String.valueOf(id));
        return Query.join(",",ids);
    }
}
