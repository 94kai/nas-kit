package top.fnaio.direct;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

/** Grants a camera temporary access to one private capture file, never to chat history. */
public final class ChatCameraProvider extends ContentProvider {
    private static String authority(Context context){return context.getPackageName()+".chat-camera";}
    private static File directory(Context context){return new File(context.getCacheDir(),"chat-camera");}
    static Uri allocate(Context context)throws IOException{
        File dir=directory(context);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        File[] captures=dir.listFiles();
        if(captures!=null)for(File old:captures){
            if(old.isFile()&&validName(old.getName())&&System.currentTimeMillis()-old.lastModified()>86400000L)old.delete();
        }
        File output=new File(dir,UUID.randomUUID()+".jpg");
        if(!output.createNewFile())throw new IOException();
        return new Uri.Builder().scheme("content").authority(authority(context)).appendPath(output.getName()).build();
    }
    static void discard(Context context,Uri uri){
        try{existing(context,uri).delete();}catch(FileNotFoundException ignored){}
    }
    private static boolean validName(String name){return name!=null&&name.matches("[0-9a-f-]{36}\\.jpg");}
    private static File existing(Context context,Uri uri)throws FileNotFoundException{
        String name=uri.getLastPathSegment();
        if(!authority(context).equals(uri.getAuthority())||uri.getPathSegments().size()!=1||!validName(name))throw new FileNotFoundException();
        File file=new File(directory(context),name);
        if(!file.isFile())throw new FileNotFoundException();
        return file;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "image/jpeg";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        return ParcelFileDescriptor.open(existing(getContext(),uri),ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(columns,1);
        try{
            File file=existing(getContext(),uri);Object[] values=new Object[columns.length];
            for(int i=0;i<columns.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))values[i]="capture.jpg";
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
