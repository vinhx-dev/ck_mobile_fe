package com.example.ecom.core.api;
import java.util.Map;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import com.example.ecom.core.api.auth.AuthNetwork;
public class HttpTransport implements ApiTransport {
 private final OkHttpClient client;
 private final String baseUrl;
 public HttpTransport(android.content.Context context) {this(AuthNetwork.get(context).client,ApiConfig.BASE_URL);}
 HttpTransport(OkHttpClient client,String baseUrl) {this.client=client;this.baseUrl=baseUrl;}
 @Override public RawResponse execute(String method,String path,Map<String,String> query,RequestBody body) throws Exception {
  HttpUrl.Builder url=HttpUrl.get(baseUrl.replaceAll("/+$", "")+path).newBuilder();
  if(query!=null)for(Map.Entry<String,String> e:query.entrySet())if(e.getValue()!=null)url.addQueryParameter(e.getKey(),e.getValue());
  okhttp3.RequestBody payload=null;
  if(body!=null){ByteArrayOutputStream out=new ByteArrayOutputStream();body.writeTo(out);payload=okhttp3.RequestBody.create(MediaType.parse(body.contentType()),out.toByteArray());}
  if(payload==null&&(method.equals("POST")||method.equals("PUT")||method.equals("PATCH")))payload=okhttp3.RequestBody.create(null,new byte[0]);
  Request request=new Request.Builder().url(url.build()).method(method,payload).build();
  try {return read(client,request);}
  catch(IOException failure) {
   // A pooled HTTP response may fail while its image-heavy body is being read.
   // Retry interrupted response bodies on fresh connections, up to three reads total.
   // A mutation or timeout is never replayed.
   if(!method.equals("GET") || failure instanceof InterruptedIOException || Thread.currentThread().isInterrupted())throw failure;
   IOException previous=failure;
   for(int attempt=0;attempt<2;attempt++) {
    try {Thread.sleep(100L*(attempt+1));}
    catch(InterruptedException interrupted) {Thread.currentThread().interrupt();throw new InterruptedIOException("Read retry interrupted");}
    OkHttpClient fresh=client.newBuilder().connectionPool(new ConnectionPool(0,1,TimeUnit.SECONDS))
        .retryOnConnectionFailure(false).build();
    try {return read(fresh,request.newBuilder().header("Connection","close").build());}
    catch(IOException next) {
     next.addSuppressed(previous); previous=next;
     if(next instanceof InterruptedIOException || Thread.currentThread().isInterrupted())throw next;
    }
    finally {fresh.connectionPool().evictAll();}
   }
   throw previous;
  }
 }
 private RawResponse read(OkHttpClient transport,Request request) throws IOException {
  try(Response response=transport.newCall(request).execute()){return new RawResponse(response.code(),response.body()!=null?response.body().string():"");}
 }
}
