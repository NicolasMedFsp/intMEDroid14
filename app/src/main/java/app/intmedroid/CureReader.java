package app.intmedroid;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

final class CureReader {
    static String grammar(JSONArray refs,int max) throws JSONException {
        List<String> ids=new ArrayList<>();
        for(int i=0;i<refs.length();i++){
            JSONArray choices=refs.getJSONObject(i).getJSONArray("choices");
            for(int j=0;j<choices.length();j++)ids.add("\"S"+(i+1)+"."+(j+1)+"\"");
        }
        if(ids.isEmpty())return "";
        return "root ::= \"NONE\" | id"+(max==1?"":" (\"\\n\" id){0,"+(max-1)+"}")+"\nid ::= "+String.join(" | ",ids);
    }
    static String answer(Context ctx,Query query,JSONArray refs,int mode,
                         AtomicReference<Process> active,BooleanSupplier current)throws Exception{
        int limit=mode==0?1:mode==1?3:5;
        StringBuilder material=new StringBuilder("Select the most relevant listed sentences, or NONE if insufficient.\n");
        for(int i=0;i<refs.length();i++)refs.getJSONObject(i).put("choices",new JSONArray());
        for(Evidence.Fact fact:Evidence.select(refs,query,mode==0?4:mode==1?8:12)){
            JSONArray choices=refs.getJSONObject(fact.ref-1).getJSONArray("choices");
            choices.put(fact.text);
            material.append("S").append(fact.ref).append(".").append(choices.length()).append(": ").append(fact.text).append('\n');
        }
        material.append("Question: ").append(query.original).append("\nIDs:");
        String grammar=grammar(refs,limit);
        if(grammar.isEmpty())return "Insufficient verified evidence. Open Sources to inspect the passages.";
        File model=LocalFiles.copy(ctx,"cure-med-q4.gguf","cure-med-b3439be1.gguf");
        if(!current.getAsBoolean())throw new InterruptedException();
        String prompt="<|im_start|>system\nAnswer in English using only the supplied evidence. Select the most relevant complete sentences in a logical order. Return only their IDs, or NONE.<|im_end|>\n<|im_start|>user\n"+material.toString().replace("<|","< |")+"<|im_end|>\n<|im_start|>assistant\n";
        File dir=new File(ctx.getApplicationInfo().nativeLibraryDir);
        ProcessBuilder builder=new ProcessBuilder(new File(dir,"libcure-runner.so").getAbsolutePath(),
            "-m",model.getPath(),"--offline","--no-conversation","--no-display-prompt","--no-warmup",
            "-t",String.valueOf(Math.min(4,Runtime.getRuntime().availableProcessors())),
            "-c","4096","-b","128","-n","48","--temp","0","--grammar",grammar,"-p",prompt);
        builder.directory(dir);
        builder.environment().put("LD_LIBRARY_PATH",dir.getPath());
        builder.redirectError(new File("/dev/null"));
        Process child=builder.start();
        active.set(child);
        try{
            child.getOutputStream().close();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(120);
            while(!child.waitFor(150,TimeUnit.MILLISECONDS)){
                if(!current.getAsBoolean())throw new InterruptedException();
                if(System.nanoTime()>deadline)throw new IOException("Model timed out");
            }
            if(child.exitValue()!=0)throw new IOException("CURE-MED exit "+child.exitValue());
            StringBuilder text=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(child.getInputStream(),StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null){if(text.length()>4096)throw new IOException("Unexpected output");text.append(line).append('\n');}
            }
            String output=text.toString().trim();
            if(output.endsWith("[end of text]"))output=output.substring(0,output.length()-13).trim();
            String checked=Writer.verified(output,refs,true);
            return checked.isEmpty()?"Insufficient verified evidence. Open Sources to inspect the passages.":checked;
        }finally{child.destroyForcibly();active.compareAndSet(child,null);}
    }
}
