package top.fnaio.direct;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;

/** 只读地打开从飞书下载到私人目录的附件，不暴露其他 App 文件。 */
public final class ChatFileProvider extends ContentProvider {
    private static String authority(Context context){return context.getPackageName()+".chat-files";}
    private static File directory(Context context){return new File(context.getNoBackupFilesDir(),"feishu-chat-files");}
    static Uri uri(Context context,File file){
        return new Uri.Builder().scheme("content").authority(authority(context)).appendPath(file.getName()).build();
    }
    private static File existing(Context context,Uri uri)throws FileNotFoundException{
        String name=uri.getLastPathSegment();
        if(name==null||!authority(context).equals(uri.getAuthority())||name.contains("/")||name.contains("\\")||name.startsWith("."))
            throw new FileNotFoundException();
        File file=new File(directory(context),name);
        if(!file.isFile())throw new FileNotFoundException();
        return file;
    }
    private static String displayName(String name){
        int at=name.indexOf('_');
        return at>=0&&at+1<name.length()?name.substring(at+1):name;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        String name=uri.getLastPathSegment();int dot=name==null?-1:name.lastIndexOf('.');
        String extension=dot>=0?name.substring(dot+1).toLowerCase():"";
        String mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return mime==null?"application/octet-stream":mime;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        return ParcelFileDescriptor.open(existing(getContext(),uri),ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(columns,1);
        try{
            File file=existing(getContext(),uri);Object[] values=new Object[columns.length];
            for(int i=0;i<columns.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))values[i]=displayName(file.getName());
                if(OpenableColumns.SIZE.equals(columns[i]))values[i]=file.length();
            }
            cursor.addRow(values);
        }catch(FileNotFoundException ignored){}
        return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
