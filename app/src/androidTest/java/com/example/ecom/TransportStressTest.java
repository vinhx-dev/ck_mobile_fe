package com.example.ecom;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.auth.AuthNetwork;
import com.example.ecom.core.api.auth.AuthRepository;
import com.example.ecom.core.api.auth.AuthResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;

/** Compares the emulator host alias with ADB's local port forwarding using identical responses. */
public final class TransportStressTest extends Instrumentation {
    private Bundle arguments;
    @Override public void onCreate(Bundle args) { super.onCreate(args); arguments=args; start(); }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            CountDownLatch login=new CountDownLatch(1);
            AtomicReference<String> error=new AtomicReference<>();
            new AuthRepository(getTargetContext()).login(arguments.getString("email"),arguments.getString("password"),new ApiCallback<AuthResponse>() {
                @Override public void onSuccess(AuthResponse value) { login.countDown(); }
                @Override public void onError(String message,int code) { error.set(message); login.countDown(); }
            });
            if(!login.await(30,TimeUnit.SECONDS) || error.get()!=null) throw new AssertionError("Login failed");
            OkHttpClient client=AuthNetwork.get(getTargetContext()).client;
            ExecutorService pool=Executors.newFixedThreadPool(4);
            StringBuilder report=new StringBuilder();
            int forwardedErrors=0;
            try {
                for(String host:new String[]{"10.0.2.2","localhost"}) {
                    List<Callable<String>> calls=new ArrayList<>();
                    for(int i=0;i<128;i++) {
                        final int product=i%2==0?37:60;
                        calls.add(() -> {
                            try(Response response=client.newCall(new Request.Builder().url("http://"+host+":8080/api/products/details/"+product).build()).execute()) {
                                String body=response.body().string();
                                if(response.code()!=200 || !body.contains("\"success\":true")) return "Invalid response";
                                return null;
                            } catch(Exception failure) { return failure.getClass().getSimpleName()+": "+failure.getMessage(); }
                        });
                    }
                    int failures=0; String first="";
                    for(Future<String> call:pool.invokeAll(calls)) {
                        String failure=call.get();
                        if(failure!=null) { failures++; if(first.isEmpty()) first=failure; }
                    }
                    report.append(host).append(": ").append(128-failures).append("/128 passed");
                    if(failures>0) report.append("; first error: ").append(first);
                    report.append('\n');
                    if(host.equals("localhost")) forwardedErrors=failures;
                }
            } finally { pool.shutdownNow(); }
            result.putString("stream",(forwardedErrors==0?"PASS":"FAIL")+" | Transport comparison\n"+report);
            finish(forwardedErrors==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
        } catch(Throwable failure) {
            result.putString("stream","FAIL | "+android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
