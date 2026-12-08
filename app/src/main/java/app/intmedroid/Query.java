package app.intmedroid;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
final class Query {
    static String norm(String q){return Normalizer.normalize(q.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replaceAll("[^a-z0-9 ]"," ").replaceAll(" +"," ").trim();}
    final String original; final boolean narrative;
    final boolean ambiguous,definition;final String topic,aspect,expression;
    Query(String question,String prior){
        original=question; narrative=norm(question).split(" ").length>=16;
        String n=norm(question), spaced=" "+n+" ";
        definition=n.matches("^(what is|what are|define|definition of) .+");
        String translated=n;
        if(spaced.contains(" cad ") && n.matches(".*(coronar|angina|atherosclero).*")) translated=translated.replaceAll("\\bcad\\b","coronary artery disease");
        ambiguous=(" "+translated+" ").contains(" cad ");
        if(n.matches(".*\\b(treat|treatment|management|therapy)\\b.*"))aspect="TREATMENT";
        else if((n.matches(".*\\b(diagnosis|criteria)\\b.*") || (!narrative && n.matches(".*\\bdiagnostic\\b.*"))))aspect="DIAGNOSIS";
        else if(n.matches(".*\\b(table|algorithm)\\b.*"))aspect="TABLE";
        else if(n.matches(".*\\b(symptoms|manifestations)\\b.*"))aspect="manifestations";
        else if(n.matches(".*\\b(cause|causes|etiology)\\b.*"))aspect="etiology";
        else aspect="";
        String stripped=translated.replaceAll("\\b(what|how|do|does|is|are|of|the|for|and|with|in|it|its|treatment|management|diagnosis|diagnostic|criteria|table|algorithm|etiology|cause|causes|manifestations|symptoms|define|definition|treat)\\b"," ").replaceAll(" +"," ").trim();
        boolean follow=n.matches("^(y |and |what about |how about ).*") || stripped.isEmpty();
        topic=follow&&!prior.isEmpty()?(stripped.isEmpty()?prior:prior+" "+stripped):stripped;
        List<String> terms=new ArrayList<>();for(String w:topic.split(" "))if(w.matches("[a-z0-9]+")&&!terms.contains(w))terms.add(w);
        expression=join(" ",terms);
    }
    static String join(String delimiter,Collection<String> parts){
        StringBuilder buf=new StringBuilder();for(String part:parts){if(buf.length()>0)buf.append(delimiter);buf.append(part);}return buf.toString();
    }
    static boolean safe(String claim,String source){
        if(claim.length()<8||claim.length()>900||claim.matches("(?is).*(https?://|\\[|<think|página \\d|page \\d).*"))return false;
        Pattern quantities=Pattern.compile("(?:[<>≤≥]\\s*)?\\d+(?:[.,]\\d+)?(?:\\s*(?:mg|mcg|µg|g|mmol|mEq|mM|mL|L|%|h)(?:/(?:kg|dL|L|h|min))*)?(?![a-zA-Z])");
        Matcher m=quantities.matcher(claim);while(m.find()){
            String value=m.group().trim();
            if(!Pattern.compile("(?<![0-9.,<>≤≥])"+Pattern.quote(value)+"(?![0-9a-zA-Z]|[.,][0-9])").matcher(source).find())return false;
        }
        return true;
    }
}


