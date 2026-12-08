package app.intmedroid;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import java.util.zip.*;
import org.json.JSONObject;
final class BookBundle {
    static String read(File f)throws IOException{
        if(f.length()>8192)throw new IOException("Manifest is too large");
        byte[] b=new byte[(int)f.length()];try(DataInputStream in=new DataInputStream(new FileInputStream(f))){in.readFully(b);}
        return new String(b,"UTF-8");
    }
    static String hash(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v));return s.toString();}
    static String unpack(File tmp,InputStream source)throws Exception{
        Map<String,String> hashes=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(source))){
            ZipEntry entry;byte[] buf=new byte[65536];
            while((entry=zip.getNextEntry())!=null){
                String name=entry.getName();if(!Arrays.asList("index.db","manifest.json","book.pdf").contains(name)||hashes.containsKey(name))throw new IOException("Unsupported package entry");
                MessageDigest sha=MessageDigest.getInstance("SHA-256");long length=0;
                try(OutputStream out=new FileOutputStream(new File(tmp,name))){
                    int n;while((n=zip.read(buf))!=-1){length+=n;if(length>(name.equals("manifest.json")?8192L:1500000000L))throw new IOException("File is too large");out.write(buf,0,n);sha.update(buf,0,n);}
                }
                hashes.put(name,hash(sha.digest()));
            }
            JSONObject m=new JSONObject(BookBundle.read(new File(tmp,"manifest.json")));
            if(m.getInt("version")!=1||m.getString("title").trim().isEmpty()||m.getString("title").length()>240||
                !m.getString("index").equals(hashes.get("index.db"))||!m.getString("pdf").equals(hashes.containsKey("book.pdf")?hashes.get("book.pdf"):""))throw new IOException("Package integrity or version check failed");
            return hashes.get("manifest.json");
        }
    }
}
