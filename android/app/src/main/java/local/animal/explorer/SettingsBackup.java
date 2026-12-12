package local.animal.explorer;

import java.io.*;
import java.util.*;

/** Versioned offline settings file, fully validated before any preference is replaced. */
public final class SettingsBackup {
    public static final String[] STRINGS={"parent_approvals","video_approvals","session_animals","favorites","recent_animals","last_animal"};
    public static final String[] FLAGS={"muted","descriptions_enabled","session_selection_enabled"};
    public static final String LIMIT="session_limit_minutes";
    private static final int MAX=128*1024;
    private SettingsBackup() {}
    public static byte[] encode(Map<String,String> input) throws IOException {
        Map<String,String> safe=validate(input);Properties props=new Properties();
        props.setProperty("format","1");props.setProperty("package","local.animal.explorer");
        for(Map.Entry<String,String> entry:safe.entrySet())props.setProperty(entry.getKey(),entry.getValue());
        ByteArrayOutputStream out=new ByteArrayOutputStream();props.store(out,"Animal Explorer settings backup; contains no media");
        if(out.size()>MAX)throw new IOException("备份过大");return out.toByteArray();
    }
    public static Map<String,String> decode(InputStream input) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;
        while((n=input.read(buf))!=-1){if(out.size()+n>MAX)throw new IOException("备份超过128KB");out.write(buf,0,n);}
        Properties props=new Properties();
        try {props.load(new ByteArrayInputStream(out.toByteArray()));}catch(IllegalArgumentException error){throw new IOException("备份格式损坏",error);}
        if(!"1".equals(props.remove("format")) || !"local.animal.explorer".equals(props.remove("package")))throw new IOException("不是受支持的动物探索设置备份");
        Map<String,String> values=new HashMap<>();for(String key:props.stringPropertyNames())values.put(key,props.getProperty(key));return validate(values);
    }
    public static Map<String,String> validate(Map<String,String> input) throws IOException {
        HashSet<String> known=new HashSet<>();Collections.addAll(known,STRINGS);Collections.addAll(known,FLAGS);known.add(LIMIT);
        if(input==null || !known.containsAll(input.keySet()))throw new IOException("备份含未知设置");
        Map<String,String> result=new HashMap<>();
        for(String key:STRINGS) {
            String value=input.get(key);if(value==null)value="";
            if(value.length()>64000)throw new IOException("备份字段过长");
            if(key.endsWith("approvals")) {
                for(String line:value.split("\n"))if(!line.isEmpty() && !line.matches("[a-z][a-z0-9_]*:[0-9a-f]{64}:[0-9a-f]{64}"))throw new IOException("开放记录损坏");
            } else value=ExplorerCollections.saved(ExplorerCollections.ids(value));
            if(key.equals("last_animal") && value.contains(","))throw new IOException("最近动物格式错误");
            if(key.equals("recent_animals")) {
                LinkedHashSet<String> recent=new LinkedHashSet<>();for(String id:ExplorerCollections.ids(value))if(recent.size()<10)recent.add(id);
                value=ExplorerCollections.saved(recent);
            }
            result.put(key,value);
        }
        for(String key:FLAGS) {
            String value=input.containsKey(key)?input.get(key):"false";
            if(!"true".equals(value) && !"false".equals(value))throw new IOException("开关格式错误");result.put(key,value);
        }
        String limit=input.containsKey(LIMIT)?input.get(LIMIT):"0";
        if(!Arrays.asList("0","5","10","15","30").contains(limit))throw new IOException("时长设置无效");result.put(LIMIT,limit);return result;
    }
}
