package app.intmedroid;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Ranks complete source sentences and audits a translation against a second model's English retranslation. */
final class Evidence {
    static final class Fact {
        final int ref; final String text; final double score;
        Fact(int ref,String text,double score){this.ref=ref;this.text=text;this.score=score;}
    }
    static List<Fact> select(JSONArray refs,Query q,int count)throws Exception{
        List<Fact> pool=new ArrayList<>();
        for(int i=0;i<refs.length();i++){
            JSONObject r=refs.getJSONObject(i);
            boolean heading=Query.norm(r.optString("section")).contains(q.topic)&&!q.aspect.isEmpty()&&Query.norm(r.optString("section")).contains(q.aspect.toLowerCase(Locale.ROOT));
            for(String s:Writer.sentences(r.getString("body"))){
                String n=" "+Query.norm(s)+" ";double score=0;int matched=0,total=0;
                for(String word:q.expression.split(" ")){if(word.isEmpty() || (q.narrative && !RankedSearch.informative(word)))continue;total++;if(n.contains(" "+word+" "))matched++;}
                if(n.matches(".*\\b(three|two|four|several|many) (major |important )?(considerations|factors|approaches)\\b.*") && !s.contains(":"))continue;
                if(n.matches(".*\\b(cost|costs|inpatient costs|expenditure)\\b.*")&&!Query.norm(q.topic).contains("cost"))continue;
                if(total==0)continue;
                if(q.narrative){
                    if(matched<Math.max(3,(int)Math.ceil(Math.sqrt(total))))continue;
                } else if(matched<total && !heading)continue;
                if(n.matches(".*\\b(table|figure|chapter) [0-9]+.*")&&s.length()<100)continue;
                if(n.matches("^ (this|these|it|they|however|therefore|such|those) .*"))continue;
                boolean intent;
                switch(q.aspect){
                    case "TREATMENT":intent=n.matches(".*\\b(therapy|treatment|treat|treated|management|intervention|administered|correct|correction|recommended)\\b.*");break;
                    case "DIAGNOSIS":intent=n.matches(".*\\b(diagnosis|diagnostic|diagnosed|criteria|confirmed|testing|test|measured)\\b.*");break;
                    case "etiology":intent=n.matches(".*\\b(cause|causes|caused|etiology|due|secondary)\\b.*");break;
                    case "manifestations":intent=n.matches(".*\\b(symptoms|manifestations|presents|present|signs)\\b.*");break;
                    default:intent=true;
                }
                if(!intent)continue;
                if(q.definition && q.aspect.isEmpty()){
                    String topic=Pattern.quote(q.topic);
                    if(q.topic.isEmpty() || !n.trim().matches("(?:the |a |an )?"+topic+"(?: syndrome| disease)? (?:is |are |refers to |denotes |describes |consists of |is defined as ).+"))continue;
                }
                score=(s.length()<=200?1:0)+(n.contains(" recommended ")||n.contains(" consists of ")?1:0)+4.0*matched/total+(heading?2:0)+(n.contains(" "+q.topic+" ")?2:0);
                pool.add(new Fact(i+1,s,score));
            }
        }
        pool.sort((x,y)->Double.compare(y.score,x.score));
        Set<String> known=new HashSet<>();List<Fact> picked=new ArrayList<>();
        for(Fact f:pool)if(known.add(Query.norm(f.text))){picked.add(f);if(picked.size()==count)break;}
        return picked;
    }
}
