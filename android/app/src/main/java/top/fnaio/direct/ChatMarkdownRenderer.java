package top.fnaio.direct;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small native Markdown renderer for received chat text. */
final class ChatMarkdownRenderer {
    private static final Pattern HEADING=Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern LIST=Pattern.compile("^\\s*([-*+]|\\d{1,3}[.)])\\s+(.*)$");
    private static final Pattern TASK=Pattern.compile("^\\[([ xX])]\\s+(.*)$");
    private static final Pattern RULE=Pattern.compile("^\\s*(?:-{3,}|\\*{3,}|_{3,})\\s*$");
    private static final Pattern TABLE_SEPARATOR=Pattern.compile("^\\s*\\|?\\s*:?-{3,}:?\\s*(?:\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$");
    private static final int CODE_BG=0xFFF0F3F2, QUOTE_BG=0xFFF3F7F5;

    private ChatMarkdownRenderer(){}

    static void render(Activity activity,LinearLayout parent,String markdown,int textColor,int mutedColor,int accentColor,int maxWidth){
        List<String> lines=splitFences(markdown.replace("\r\n","\n").replace('\r','\n'));
        HashMap<Integer,Integer> codeEnds=fencePairs(lines);
        for(int i=0;i<lines.size();){
            String line=lines.get(i),trim=line.trim();
            if(trim.isEmpty()){i++;continue;}
            if(trim.startsWith("```")||trim.startsWith("~~~")){
                String fence=trim.substring(0,3);int inner=trim.indexOf(fence,3);
                if(inner>3){addCode(activity,parent,trim.substring(3,inner).trim(),textColor,maxWidth);i++;continue;}
                Integer end=codeEnds.get(i);
                // 落单的围栏（正文里只剩收尾那一行）按普通文字显示，不能把后面内容全吞成代码。
                if(end==null){add(parent,text(activity,inline(activity,trim,textColor,accentColor),16,textColor,maxWidth));i++;continue;}
                StringBuilder code=new StringBuilder();
                for(int j=i+1;j<end;j++)code.append(lines.get(j)).append('\n');
                addCode(activity,parent,code.toString(),textColor,maxWidth);i=end+1;continue;
            }
            Matcher heading=HEADING.matcher(trim);
            if(heading.matches()){
                int level=heading.group(1).length();TextView title=text(activity,inline(activity,heading.group(2),textColor,accentColor),level==1?20:level==2?18:16,textColor,maxWidth);
                title.setTypeface(null,Typeface.BOLD);title.setPadding(0,dp(activity,level<=2?7:4),0,dp(activity,3));add(parent,title);i++;continue;
            }
            if(RULE.matcher(trim).matches()){View rule=new View(activity);rule.setBackgroundColor(0xFFE1E8E5);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(activity,1));lp.topMargin=dp(activity,7);lp.bottomMargin=dp(activity,7);parent.addView(rule,lp);i++;continue;}
            if(trim.startsWith(">")){
                StringBuilder quote=new StringBuilder();
                while(i<lines.size()&&lines.get(i).trim().startsWith(">")){String q=lines.get(i).trim().substring(1);if(q.startsWith(" "))q=q.substring(1);quote.append(q).append('\n');i++;}
                addQuote(activity,parent,quote.toString().trim(),mutedColor,accentColor,maxWidth);continue;
            }
            Matcher list=LIST.matcher(line);
            if(list.matches()){
                int indent=0;while(indent<line.length()&&line.charAt(indent)==' ')indent++;
                String marker=list.group(1).matches("\\d{1,3}[.)]")?list.group(1):"•";
                String item=list.group(2);Matcher task=TASK.matcher(item);
                if(task.matches()){marker=" ".equals(task.group(1))?"☐":"☑";item=task.group(2);}
                addListItem(activity,parent,marker,item,textColor,accentColor,maxWidth,Math.min(3,indent/2));i++;continue;
            }
            if(isTableStart(lines,i)){
                String[] header=cells(trim), alignment=cells(lines.get(i+1));i+=2;
                HorizontalScrollView sc=new HorizontalScrollView(activity);
                LinearLayout table=new LinearLayout(activity);table.setOrientation(LinearLayout.VERTICAL);table.setBackgroundColor(0xFFE1E8E5);
                int width=Math.max(dp(activity,48),maxWidth/header.length-dp(activity,1));
                addTableRow(activity,table,header,alignment,header.length,width,textColor,accentColor,true);
                while(i<lines.size()&&lines.get(i).contains("|")&&!isBlockStart(lines.get(i))&&!isTableStart(lines,i)){
                    addTableRow(activity,table,cells(lines.get(i++)),alignment,header.length,width,textColor,accentColor,false);
                }
                sc.addView(table,new HorizontalScrollView.LayoutParams(-2,-2));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(activity,4);lp.bottomMargin=dp(activity,4);parent.addView(sc,lp);
                continue;
            }
            StringBuilder paragraph=new StringBuilder();
            while(i<lines.size()&&!lines.get(i).trim().isEmpty()&&!isBlockStart(lines.get(i))&&!isTableStart(lines,i)){
                if(paragraph.length()>0)paragraph.append('\n');paragraph.append(lines.get(i).trim());i++;
            }
            if(paragraph.length()>0)add(parent,text(activity,inline(activity,paragraph.toString(),textColor,accentColor),16,textColor,maxWidth));
        }
    }
    private static boolean isTableStart(List<String> lines,int i){
        return i+1<lines.size()&&lines.get(i).contains("|")&&TABLE_SEPARATOR.matcher(lines.get(i+1).trim()).matches()
            &&cells(lines.get(i)).length==cells(lines.get(i+1)).length;
    }

    /** 上游（飞书卡片）常把围栏粘在正文行长尾；先拆成独立一行，围栏才能按行识别。 */
    private static List<String> splitFences(String source){
        ArrayList<String> out=new ArrayList<>();
        for(String line:source.split("\n",-1))splitFence(line,out);
        return out;
    }
    private static void splitFence(String line,List<String> out){
        int at=fenceAt(line);
        if(at<=0){out.add(line);return;}
        String head=line.substring(0,at).trim();
        if(head.startsWith(">")||head.startsWith("|")){out.add(line);return;}
        out.add(line.substring(0,at));splitFence(line.substring(at),out);
    }
    private static int fenceAt(String line){
        int ticks=line.indexOf("```"),tildes=line.indexOf("~~~");
        return ticks<0?tildes:tildes<0?ticks:Math.min(ticks,tildes);
    }
    /** 围栏按出现顺序两两配对；奇数个时最后一个落单，由调用方当普通文字处理。 */
    private static HashMap<Integer,Integer> fencePairs(List<String> lines){
        ArrayList<Integer> marks=new ArrayList<>();
        for(int i=0;i<lines.size();i++){String trim=lines.get(i).trim();if(trim.startsWith("```")||trim.startsWith("~~~"))marks.add(i);}
        HashMap<Integer,Integer> pairs=new HashMap<>();
        for(int k=0;k+1<marks.size();k+=2)pairs.put(marks.get(k),marks.get(k+1));
        return pairs;
    }

    private static boolean isBlockStart(String line){
        String trim=line.trim();
        return trim.startsWith("```")||trim.startsWith("~~~")||HEADING.matcher(trim).matches()||RULE.matcher(trim).matches()||trim.startsWith(">")||LIST.matcher(line).matches();
    }
    private static String[] cells(String row){String value=row.trim();if(value.startsWith("|"))value=value.substring(1);if(value.endsWith("|")&&!value.endsWith("\\|"))value=value.substring(0,value.length()-1);String[] raw=value.split("(?<!\\\\)\\|",-1);for(int i=0;i<raw.length;i++)raw[i]=raw[i].trim();return raw;}
    private static void addTableRow(Activity activity,LinearLayout parent,String[] cells,String[] alignment,int columns,int width,int textColor,int accentColor,boolean header){
        LinearLayout row=new LinearLayout(activity);row.setBaselineAligned(false);
        for(int i=0;i<columns;i++){
            TextView cell=text(activity,inline(activity,i<cells.length?cells[i]:"",textColor,accentColor),14,textColor,width);
            if(header)cell.setTypeface(null,Typeface.BOLD);
            String rule=alignment[i];cell.setGravity(Gravity.TOP|(rule.endsWith(":")?(rule.startsWith(":")?Gravity.CENTER_HORIZONTAL:Gravity.END):Gravity.START));
            cell.setBackgroundColor(header?0xFFEAF2EF:Color.WHITE);cell.setPadding(dp(activity,10),dp(activity,8),dp(activity,10),dp(activity,8));
            LinearLayout.LayoutParams span=new LinearLayout.LayoutParams(width,-1);span.leftMargin=dp(activity,1);span.topMargin=dp(activity,1);
            if(i==columns-1)span.rightMargin=dp(activity,1);row.addView(cell,span);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.bottomMargin=dp(activity,1);parent.addView(row,lp);
    }
    private static void addListItem(Activity activity,LinearLayout parent,String marker,String content,int textColor,int accentColor,int maxWidth,int indent){
        LinearLayout row=new LinearLayout(activity);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.TOP);
        TextView bullet=text(activity,marker,16,accentColor,maxWidth);bullet.setTypeface(null,Typeface.BOLD);bullet.setMinWidth(dp(activity,22));row.addView(bullet,new LinearLayout.LayoutParams(dp(activity,22),-2));
        TextView body=text(activity,inline(activity,content,textColor,accentColor),16,textColor,maxWidth-dp(activity,22));row.addView(body,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.leftMargin=dp(activity,indent*10);lp.topMargin=dp(activity,1);lp.bottomMargin=dp(activity,1);parent.addView(row,lp);
    }
    private static void addQuote(Activity activity,LinearLayout parent,String content,int mutedColor,int accentColor,int maxWidth){
        LinearLayout row=new LinearLayout(activity);row.setOrientation(LinearLayout.HORIZONTAL);View bar=new View(activity);bar.setBackgroundColor(accentColor);row.addView(bar,new LinearLayout.LayoutParams(dp(activity,3),-1));
        TextView body=text(activity,inline(activity,content,mutedColor,accentColor),15,mutedColor,maxWidth-dp(activity,20));body.setBackgroundColor(QUOTE_BG);body.setPadding(dp(activity,9),dp(activity,6),dp(activity,8),dp(activity,6));row.addView(body,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(activity,4);lp.bottomMargin=dp(activity,4);parent.addView(row,lp);
    }
    private static void addCode(Activity activity,LinearLayout parent,String code,int textColor,int maxWidth){
        TextView body=text(activity,code,13,textColor,maxWidth);body.setTypeface(Typeface.MONOSPACE);body.setBackgroundColor(CODE_BG);body.setPadding(dp(activity,10),dp(activity,8),dp(activity,10),dp(activity,8));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(activity,4);lp.bottomMargin=dp(activity,4);parent.addView(body,lp);
    }
    private static TextView text(Activity activity,CharSequence content,int size,int color,int maxWidth){
        TextView view=new TextView(activity);view.setText(content);view.setTextSize(size);view.setTextColor(color);view.setIncludeFontPadding(false);view.setTextIsSelectable(true);view.setLineSpacing(dp(activity,2),1f);view.setMaxWidth(maxWidth);view.setPadding(0,dp(activity,2),0,dp(activity,3));
        if(content instanceof Spanned&&((Spanned)content).getSpans(0,content.length(),ClickableSpan.class).length>0)view.setMovementMethod(LinkMovementMethod.getInstance());
        return view;
    }
    private static void add(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(-2,-2));}
    private static int dp(Activity activity,int value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}

    private static CharSequence inline(Activity activity,String source,int textColor,int accentColor){
        SpannableStringBuilder out=new SpannableStringBuilder();int i=0;
        while(i<source.length()){
            char c=source.charAt(i);
            if(c=='\\'&&i+1<source.length()){out.append(source.charAt(i+1));i+=2;continue;}
            if(c=='`'){
                int end=source.indexOf('`',i+1);if(end>i+1){int start=out.length();out.append(source,i+1,end);out.setSpan(new TypefaceSpan("monospace"),start,out.length(),Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);out.setSpan(new BackgroundColorSpan(CODE_BG),start,out.length(),Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);i=end+1;continue;}
            }
            if((c=='*'||c=='_')&&i+1<source.length()&&source.charAt(i+1)==c){
                String delimiter=source.substring(i,i+2);int end=source.indexOf(delimiter,i+2);
                if(end>i+2){int start=out.length();out.append(inline(activity,source.substring(i+2,end),textColor,accentColor));out.setSpan(new StyleSpan(Typeface.BOLD),start,out.length(),Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);i=end+2;continue;}
            }
            if(c=='~'&&i+1<source.length()&&source.charAt(i+1)=='~'){
                int end=source.indexOf("~~",i+2);if(end>i+2){int start=out.length();out.append(inline(activity,source.substring(i+2,end),textColor,accentColor));out.setSpan(new StrikethroughSpan(),start,out.length(),Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);i=end+2;continue;}
            }
            if((c=='*'||c=='_')&&i+1<source.length()){
                int end=source.indexOf(c,i+1);if(end>i+1&&(end+1>=source.length()||source.charAt(end+1)!=c)){int start=out.length();out.append(inline(activity,source.substring(i+1,end),textColor,accentColor));out.setSpan(new StyleSpan(Typeface.ITALIC),start,out.length(),Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);i=end+1;continue;}
            }
            if(c=='!'&&i+2<source.length()&&source.charAt(i+1)=='['){
                int labelEnd=source.indexOf("](",i+2);if(labelEnd>i+1){int urlEnd=source.indexOf(')',labelEnd+2);if(urlEnd>labelEnd+2){String alt=source.substring(i+2,labelEnd).trim(),url=source.substring(labelEnd+2,urlEnd).trim();int start=out.length();out.append(alt.isEmpty()?"[图片]":"[图片: "+alt+"]");int end=out.length();if(end>start&&safeUrl(url))addLink(activity,out,start,end,url,accentColor);i=urlEnd+1;continue;}}
            }
            if(c=='['){
                int labelEnd=source.indexOf("](",i+1);if(labelEnd>i){int urlEnd=source.indexOf(')',labelEnd+2);if(urlEnd>labelEnd+2){String label=source.substring(i+1,labelEnd),url=source.substring(labelEnd+2,urlEnd).trim();int start=out.length();out.append(inline(activity,label,textColor,accentColor));int end=out.length();if(end>start&&safeUrl(url))addLink(activity,out,start,end,url,accentColor);i=urlEnd+1;continue;}}
            }
            if(c=='<'){
                int end=source.indexOf('>',i+1);if(end>i+1){String url=source.substring(i+1,end);if(safeUrl(url)){int start=out.length();out.append(url);addLink(activity,out,start,out.length(),url,accentColor);i=end+1;continue;}}
            }
            out.append(c);i++;
        }
        return out;
    }
    private static boolean safeUrl(String value){try{Uri uri=Uri.parse(value);String scheme=uri.getScheme();return ("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))&&uri.getHost()!=null;}catch(Exception e){return false;}}
    private static void addLink(Activity activity,SpannableStringBuilder out,int start,int end,String url,int accentColor){
        if(start>=end)return;out.setSpan(new ClickableSpan(){@Override public void onClick(View widget){try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception ignored){}}@Override public void updateDrawState(TextPaint ds){super.updateDrawState(ds);ds.setColor(accentColor);ds.setUnderlineText(true);}},start,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new ForegroundColorSpan(accentColor),start,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);out.setSpan(new UnderlineSpan(),start,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
