package com.iingstd.token;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
  LinearLayout root; EditText name,meter,token; Spinner nominal; TextView priceText;
  JSONArray records = new JSONArray(); JSONObject prices = new JSONObject(); JSONArray customers = new JSONArray();
  String[] amounts={"5000","10000","15000","20000","50000","100000","200000","500000","1000000"};
  int green=Color.rgb(4,120,87);
  String lastReceipt="";
  String money(String v){try{return "Rp"+String.format(new Locale("id","ID"),"%,d",Long.parseLong(v)).replace(',','.');}catch(Exception e){return "Rp0";}}
  String val(EditText e){return e.getText().toString().trim();}
  void load(){try{records=new JSONArray(getPreferences(0).getString("records","[]"));prices=new JSONObject(getPreferences(0).getString("prices","{}"));customers=new JSONArray(getPreferences(0).getString("customers","[]"));}catch(Exception e){} migrateCustomers();}
  void save(){getPreferences(0).edit().putString("records",records.toString()).putString("prices",prices.toString()).putString("customers",customers.toString()).apply();}
  int customerIndex(String meterId){for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null&&meterId.equals(o.optString("meter")))return i;}return -1;}
  void saveCustomer(String n,String m){if(n.isEmpty()||m.isEmpty())return;try{JSONObject o=new JSONObject();o.put("name",n);o.put("meter",m);int index=customerIndex(m);if(index>=0)customers.put(index,o);else customers.put(o);save();}catch(Exception ignored){}}
  void migrateCustomers(){if(getPreferences(0).getBoolean("customers_migrated",false))return;for(int i=0;i<records.length();i++){JSONObject o=records.optJSONObject(i);if(o!=null)saveCustomer(o.optString("name"),o.optString("meter"));}getPreferences(0).edit().putBoolean("customers_migrated",true).apply();}
  void deleteCustomer(int index){JSONArray next=new JSONArray();for(int i=0;i<customers.length();i++)if(i!=index)next.put(customers.opt(i));customers=next;save();}

  String getPrice(String a){
    String fallback;
    switch(a){
      case "5000": fallback="9000"; break;
      case "10000": fallback="14000"; break;
      case "15000": fallback="19000"; break;
      case "20000": fallback="24000"; break;
      case "50000": fallback="55000"; break;
      case "100000": fallback="105000"; break;
      case "500000": fallback="510000"; break;
      case "1000000": fallback="1010000"; break;
      default: fallback=String.valueOf(Long.parseLong(a)+3000);
    }
    return prices.optString(a,fallback);
  }
  void applyRequestedPricesOnce(){
    if(getPreferences(0).getBoolean("requested_prices_v2",false))return;
    String[][] requested={{"5000","9000"},{"10000","14000"},{"15000","19000"},{"20000","24000"},{"50000","55000"},{"100000","105000"},{"500000","510000"},{"1000000","1010000"}};
    try{
      for(String[] item:requested)prices.put(item[0],item[1]);
      save();
      getPreferences(0).edit().putBoolean("requested_prices_v2",true).apply();
    }catch(Exception ignored){}
  }
  public void onCreate(Bundle b){super.onCreate(b);load();applyRequestedPricesOnce();home();if(b==null)importShare(getIntent());}

  void importShare(Intent intent){
    if(intent==null || !Intent.ACTION_SEND.equals(intent.getAction()))return;
    form();
    if("text/plain".equals(intent.getType())){
      CharSequence s=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
      if(s!=null)applyImported(s.toString());else toast("Teks kosong");
      return;
    }
    android.net.Uri uri=intent.getParcelableExtra(Intent.EXTRA_STREAM);
    if(uri==null){toast("Gambar tidak tersedia");return;}
    final EditText target=token;
    final com.google.mlkit.vision.text.TextRecognizer recognizer=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
    try{
      com.google.mlkit.vision.common.InputImage image=com.google.mlkit.vision.common.InputImage.fromFilePath(this,uri);
      toast("Membaca struk...");
      recognizer.process(image).addOnSuccessListener(result->{if(token==target&&target.isShown()&&!isFinishing())applyImported(receiptRows(result));})
        .addOnFailureListener(e->toast("OCR gagal. Isi data secara manual."))
        .addOnCompleteListener(t->recognizer.close());
    }catch(Exception e){recognizer.close();toast("Gambar tidak dapat dibaca");}
  }
  String uniqueMatch(String text,String regex){
    java.util.regex.Matcher m=java.util.regex.Pattern.compile(regex).matcher(text);
    String value="";
    while(m.find()){String next=m.group(1).trim();if(!value.isEmpty()&&!value.equals(next))return "";value=next;}
    return value;
  }

  String receiptRows(com.google.mlkit.vision.text.Text result){
    java.util.ArrayList<com.google.mlkit.vision.text.Text.Line> lines=new java.util.ArrayList<>();
    for(com.google.mlkit.vision.text.Text.TextBlock b:result.getTextBlocks())for(com.google.mlkit.vision.text.Text.Line l:b.getLines())if(l.getBoundingBox()!=null)lines.add(l);
    lines.sort((a,b)->Integer.compare(a.getBoundingBox().centerY(),b.getBoundingBox().centerY()));
    StringBuilder out=new StringBuilder();
    while(!lines.isEmpty()){
      com.google.mlkit.vision.text.Text.Line first=lines.remove(0);
      android.graphics.Rect r=first.getBoundingBox();
      java.util.ArrayList<com.google.mlkit.vision.text.Text.Line> row=new java.util.ArrayList<>();row.add(first);
      for(java.util.Iterator<com.google.mlkit.vision.text.Text.Line> it=lines.iterator();it.hasNext();){
        com.google.mlkit.vision.text.Text.Line l=it.next();android.graphics.Rect q=l.getBoundingBox();
        if(Math.abs(q.centerY()-r.centerY())<=Math.max(3,Math.min(r.height(),q.height())/2)){row.add(l);it.remove();}
      }
      row.sort((a,b)->Integer.compare(a.getBoundingBox().left,b.getBoundingBox().left));
      for(com.google.mlkit.vision.text.Text.Line l:row)out.append(l.getText()).append(" ");
      out.append("\n");
    }
    return out.toString();
  }
  long receiptMoney(String text,String label){
    String v=uniqueMatch(text,"(?im)^[ \\t]*"+label+"[ \\t]*[:=]?[ \\t]*(?:Rp\\.?[ \\t]*)?([0-9.]+)(?:,00)?[ \\t]*$");
    try{return Long.parseLong(v.replace(".",""));}catch(Exception e){return -1;}
  }

  void applyImported(String text){
    String t=uniqueMatch(text,"(?<![0-9])([0-9]{4}(?:[ \\t-]*[0-9]{4}){4})(?![0-9])").replaceAll("[^0-9]","");
    if(t.length()==20)token.setText(t);
    String n=uniqueMatch(text,"(?im)^[ \\t]*nama(?: pelanggan)?[ \\t]*[:=]?[ \\t]+([^\\r\\n]+)");
    String m=uniqueMatch(text,"(?im)^[ \\t]*id[ \\t]*pel(?:anggan)?[ \\t]*[:=]?[ \\t]*([0-9]{10,13})(?![0-9])");
    if(m.isEmpty())m=uniqueMatch(text,"(?im)^[ \\t]*(?:no\\.?[ \\t]*meter|nomor meter)[ \\t]*[:=]?[ \\t]*([0-9]{10,13})(?![0-9])");
    if(!n.isEmpty())name.setText(n);
    if(!m.isEmpty()){meter.setText(m);int i=customerIndex(m);if(n.isEmpty()&&i>=0)name.setText(customers.optJSONObject(i).optString("name"));}
    String a=uniqueMatch(text,"(?im)^\\s*(?:nominal(?: token)?|nilai token|rp token)\\s*[:=]?\\s*(?:Rp\\.?\\s*)?([0-9.]+)(?:,00)?\\s*$").replace(".","");
    if(a.isEmpty()){
      long paid=receiptMoney(text,"RP[ \\t]+BAYAR"),admin=receiptMoney(text,"BIAYA[ \\t]+ADMIN(?:[ \\t]+PAYMENT[ \\t]+CHANNEL)?");
      if(paid>=0&&admin>=0&&paid>admin)a=String.valueOf(paid-admin);
    }
    boolean found=false;
    for(int i=0;i<amounts.length;i++)if(amounts[i].equals(a)){nominal.setSelection(i);found=true;break;}
    new AlertDialog.Builder(this).setTitle("Periksa hasil impor")
      .setMessage("Pastikan nama, nomor meter, nominal dan 20 digit token sesuai struk asli sebelum menyimpan atau mencetak."+(found?"":"\nNominal belum terdeteksi. Pilih nominal secara manual.")+(t.length()==20?"":"\nToken belum terdeteksi secara unik. Isi manual."))
      .setPositiveButton("Periksa",null).show();
  }

  static final int REQ_BACKUP_DATA=7101;
  static final int REQ_RESTORE_DATA=7102;

  void backupData(){
    Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("application/json");
    intent.putExtra(Intent.EXTRA_TITLE,"IING-STD-Backup-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+".json");
    try{startActivityForResult(intent,REQ_BACKUP_DATA);}
    catch(Exception e){toast("Tidak bisa membuka penyimpanan untuk backup");}
  }

  void restoreData(){
    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("*/*");
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try{startActivityForResult(intent,REQ_RESTORE_DATA);}
    catch(Exception e){toast("Tidak bisa membuka file backup");}
  }

  @Override
  protected void onActivityResult(int requestCode,int resultCode,Intent data){
    super.onActivityResult(requestCode,resultCode,data);
    if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
    if(requestCode==REQ_BACKUP_DATA)writeBackup(data.getData());
    else if(requestCode==REQ_RESTORE_DATA)confirmRestore(data.getData());
  }

  void writeBackup(android.net.Uri uri){
    try{
      android.content.SharedPreferences prefs=getPreferences(0);
      JSONObject backup=new JSONObject();
      backup.put("format","IING_STD_TOKEN_BACKUP");
      backup.put("version",1);
      backup.put("application_id","com.iingstd.token");
      backup.put("created_at",new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ",Locale.US).format(new Date()));
      JSONObject values=new JSONObject();
      for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
        Object value=entry.getValue();
        JSONObject item=new JSONObject();
        if(value instanceof String){item.put("type","string");item.put("value",value);}
        else if(value instanceof Boolean){item.put("type","boolean");item.put("value",value);}
        else if(value instanceof Integer){item.put("type","int");item.put("value",value);}
        else if(value instanceof Long){item.put("type","long");item.put("value",value);}
        else if(value instanceof Float){item.put("type","float");item.put("value",value);}
        else if(value instanceof Set){
          JSONArray array=new JSONArray();
          for(Object part:(Set<?>)value){
            if(!(part instanceof String))throw new Exception("Tipe data pengaturan tidak didukung");
            array.put(part);
          }
          item.put("type","string_set");item.put("value",array);
        }else{throw new Exception("Ada tipe data yang belum didukung: "+entry.getKey());}
        values.put(entry.getKey(),item);
      }
      backup.put("preferences",values);
      try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
        if(out==null)throw new Exception("File tujuan tidak bisa dibuka");
        out.write(backup.toString(2).getBytes("UTF-8"));
        out.flush();
      }
      toast("Backup berhasil disimpan. Jangan hapus file ini.");
    }catch(Exception e){toast("Backup gagal: "+(e.getMessage()==null?"kesalahan file":e.getMessage()));}
  }

  void confirmRestore(android.net.Uri uri){
    new AlertDialog.Builder(this).setTitle("Pulihkan data aplikasi?")
      .setMessage("Data dan pengaturan yang sekarang tersimpan akan diganti dengan isi file backup. Pastikan file yang dipilih benar. Sebaiknya buat backup terbaru terlebih dahulu.")
      .setPositiveButton("Pulihkan",(d,w)->readBackup(uri))
      .setNegativeButton("Batal",null).show();
  }

  void readBackup(android.net.Uri uri){
    try{
      ByteArrayOutputStream buffer=new ByteArrayOutputStream();
      try(InputStream in=getContentResolver().openInputStream(uri)){
        if(in==null)throw new Exception("File tidak bisa dibuka");
        byte[] chunk=new byte[8192];int count;int total=0;
        while((count=in.read(chunk))!=-1){
          total+=count;
          if(total>20*1024*1024)throw new Exception("Ukuran file backup terlalu besar");
          buffer.write(chunk,0,count);
        }
      }
      String raw=new String(buffer.toByteArray(),"UTF-8").trim();
      if(raw.startsWith("<map")){restoreXmlBackup(raw);return;}
      JSONObject backup=new JSONObject(raw);
      if(!"IING_STD_TOKEN_BACKUP".equals(backup.optString("format"))||
         backup.optInt("version",-1)!=1||
         !"com.iingstd.token".equals(backup.optString("application_id")))
        throw new Exception("File bukan backup IING STD yang didukung");
      JSONObject values=backup.optJSONObject("preferences");
      if(values==null)throw new Exception("Isi file backup tidak lengkap");

      android.content.SharedPreferences.Editor editor=getPreferences(0).edit().clear();
      Iterator<String> keys=values.keys();
      while(keys.hasNext()){
        String key=keys.next();
        JSONObject item=values.optJSONObject(key);
        if(item==null||!item.has("value"))throw new Exception("Data backup rusak pada "+key);
        String type=item.optString("type");
        Object value=item.opt("value");
        if("string".equals(type)&&value instanceof String)editor.putString(key,(String)value);
        else if("boolean".equals(type)&&value instanceof Boolean)editor.putBoolean(key,(Boolean)value);
        else if("int".equals(type)&&value instanceof Number)editor.putInt(key,((Number)value).intValue());
        else if("long".equals(type)&&value instanceof Number)editor.putLong(key,((Number)value).longValue());
        else if("float".equals(type)&&value instanceof Number)editor.putFloat(key,((Number)value).floatValue());
        else if("string_set".equals(type)&&value instanceof JSONArray){
          JSONArray array=(JSONArray)value;HashSet<String> set=new HashSet<>();
          for(int i=0;i<array.length();i++){Object part=array.get(i);if(!(part instanceof String))throw new Exception("Daftar pengaturan backup rusak");set.add((String)part);}
          editor.putStringSet(key,set);
        }else throw new Exception("Format data backup tidak cocok pada "+key);
      }
      if(!editor.commit())throw new Exception("Android gagal menyimpan data hasil pemulihan");
      load();
      home();
      toast("Restore berhasil. Data aplikasi sudah dipulihkan.");
    }catch(Exception e){toast("Restore gagal. Data lama tidak diubah: "+(e.getMessage()==null?"file tidak valid":e.getMessage()));}
  }

  void restoreXmlBackup(String xml) throws Exception {
    XmlPullParser parser=android.util.Xml.newPullParser();
    parser.setInput(new java.io.StringReader(xml));
    android.content.SharedPreferences.Editor editor=getPreferences(0).edit().clear();
    int event;
    boolean rootFound=false;
    while((event=parser.next())!=XmlPullParser.END_DOCUMENT){
      if(event==XmlPullParser.START_TAG){
        String tag=parser.getName();
        if("map".equals(tag)){rootFound=true;continue;}
        if(!rootFound)throw new Exception("Struktur XML bukan SharedPreferences");
        String key=parser.getAttributeValue(null,"name");
        if(key==null)throw new Exception("Nama data XML tidak ada");
        if("string".equals(tag)){
          editor.putString(key,parser.nextText());
        }else if("boolean".equals(tag)){
          String value=parser.getAttributeValue(null,"value");
          if(!"true".equals(value)&&!"false".equals(value))throw new Exception("Nilai boolean XML rusak");
          editor.putBoolean(key,Boolean.parseBoolean(value));
        }else if("int".equals(tag)){
          editor.putInt(key,Integer.parseInt(parser.getAttributeValue(null,"value")));
        }else if("long".equals(tag)){
          editor.putLong(key,Long.parseLong(parser.getAttributeValue(null,"value")));
        }else if("float".equals(tag)){
          editor.putFloat(key,Float.parseFloat(parser.getAttributeValue(null,"value")));
        }else if("set".equals(tag)){
          HashSet<String> set=new HashSet<>();
          int depth=parser.getDepth();
          while((event=parser.next())!=XmlPullParser.END_DOCUMENT){
            if(event==XmlPullParser.END_TAG&&parser.getDepth()==depth)break;
            if(event==XmlPullParser.START_TAG&&"string".equals(parser.getName()))set.add(parser.nextText());
          }
          editor.putStringSet(key,set);
        }else throw new Exception("Tipe XML tidak didukung: "+tag);
      }
    }
    if(!rootFound)throw new Exception("File XML tidak memiliki elemen map");
    if(!editor.commit())throw new Exception("Android gagal menyimpan data hasil pemulihan");
    load();home();toast("Restore XML berhasil. Data aplikasi sudah dipulihkan.");
  }

  int dp(int v){return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
  GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
  LinearLayout panel(){
    root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(18),dp(18),dp(24));root.setBackgroundColor(Color.rgb(240,247,244));
    ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.addView(root);setContentView(sc);return root;
  }
  TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.rgb(20,50,40));t.setPadding(0,12,0,12);root.addView(t);return t;}
  Button button(String s,Runnable r){
    Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(16);b.setTypeface(null,Typeface.BOLD);b.setTextColor(Color.WHITE);
    b.setBackground(shape(green,14));b.setElevation(dp(3));b.setPadding(dp(12),dp(12),dp(12),dp(12));
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(56));p.setMargins(0,dp(6),0,dp(8));root.addView(b,p);b.setOnClickListener(v->r.run());return b;
  }
  EditText field(String hint,int type){
    EditText e=new EditText(this);e.setHint(hint);e.setTextSize(18);e.setInputType(type);e.setSingleLine(true);
    GradientDrawable bg=shape(Color.WHITE,12);bg.setStroke(dp(1),Color.rgb(204,224,216));e.setBackground(bg);e.setPadding(dp(14),0,dp(14),0);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(54));p.setMargins(0,dp(3),0,dp(10));root.addView(e,p);return e;
  }
  void header(String title){
    LinearLayout banner=new LinearLayout(this);banner.setOrientation(1);banner.setPadding(dp(20),dp(18),dp(20),dp(18));
    GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.rgb(3,73,57),Color.rgb(5,150,105)});
    bg.setCornerRadius(dp(20));banner.setBackground(bg);banner.setElevation(dp(4));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.setMargins(0,0,0,dp(18));root.addView(banner,bp);
    TextView brand=new TextView(this);brand.setText("⚡ IING STD");brand.setTextColor(Color.WHITE);brand.setTextSize(29);brand.setLetterSpacing(0.07f);brand.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD));banner.addView(brand);
    TextView subtitle=new TextView(this);subtitle.setText(title);subtitle.setTextColor(Color.rgb(209,250,229));subtitle.setTextSize(17);subtitle.setPadding(0,dp(4),0,0);banner.addView(subtitle);
  }
  void home(){panel();header("Token Listrik");button("＋ Transaksi Baru",()->form());button("👥 Daftar Pelanggan",()->customerPage());button("🖨 Ganti Printer Bluetooth",()->printerSettings());button("☰ Daftar Harga",()->pricePage());button("◷ Riwayat Transaksi",()->history());button("⬇ Backup Data",()->backupData());button("⬆ Restore Data",()->restoreData());label("Data disimpan offline di HP. Backup tersimpan di lokasi yang Kakak pilih.",15);}
  void form(){panel();header("Catat Token Listrik");label("Nama pelanggan",16);name=field("Nama pelanggan",1);label("Nomor meter / ID PLN",16);meter=field("Nomor meter",2);label("Pilih nominal token",16);
    nominal=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Rp5.000","Rp10.000","Rp15.000","Rp20.000","Rp50.000","Rp100.000","Rp200.000","Rp500.000","Rp1.000.000"});nominal.setAdapter(adapter);root.addView(nominal);
    priceText=label("",20);nominal.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){priceText.setText("Harga jual: "+money(getPrice(amounts[pos])));}});
    label("Nomor token (20 digit)",16);token=field("Masukkan 20 angka",2);
    token.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
    token.addTextChangedListener(new android.text.TextWatcher(){
      boolean editing=false;
      public void beforeTextChanged(CharSequence s,int start,int count,int after){}
      public void onTextChanged(CharSequence s,int start,int before,int count){}
      public void afterTextChanged(android.text.Editable e){
        if(editing)return;
        String digits=e.toString().replaceAll("[^0-9]","");
        if(digits.length()>20)digits=digits.substring(0,20);
        StringBuilder formatted=new StringBuilder();
        for(int i=0;i<digits.length();i++){if(i>0&&i%4==0)formatted.append(' ');formatted.append(digits.charAt(i));}
        String result=formatted.toString();
        if(!result.equals(e.toString())){
          int cursor=token.getSelectionStart(),beforeDigits=0;
          for(int i=0;i<Math.min(Math.max(cursor,0),e.length());i++)if(Character.isDigit(e.charAt(i)))beforeDigits++;
          int newCursor=Math.min(result.length(),beforeDigits+(beforeDigits>0?(beforeDigits-1)/4:0));
          editing=true;token.setText(result);token.setSelection(newCursor);editing=false;
        }
      }
    });
    button("📋 TEMPEL TOKEN",()->{
      android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      if(cb==null||!cb.hasPrimaryClip()){toast("Clipboard kosong");return;}
      ClipData clip=cb.getPrimaryClip();
      if(clip==null||clip.getItemCount()==0){toast("Clipboard kosong");return;}
      CharSequence pasted=clip.getItemAt(0).coerceToText(this);
      String digits=pasted==null?"":pasted.toString().replaceAll("[\\s-]","");
      if(!digits.matches("[0-9]{20}")){toast("Teks yang ditempel harus tepat 20 angka token");return;}
      token.setText(digits);token.setSelection(token.length());
    });
    button("Pilih Pelanggan Tersimpan",()->chooseCustomer());button("Simpan Transaksi",()->store());button("Kembali",()->home());
  }
  void chooseCustomer(){
    if(customers.length()==0){new AlertDialog.Builder(this).setMessage("Belum ada pelanggan. Tambahkan pelanggan terlebih dahulu.").setPositiveButton("Tambah", (d,w)->editCustomer(-1,false)).setNegativeButton("Batal",null).show();return;}
    String[] options=new String[customers.length()];
    for(int i=0;i<options.length;i++){JSONObject o=customers.optJSONObject(i);options[i]=o.optString("name")+" - "+o.optString("meter");}
    new AlertDialog.Builder(this).setTitle("Pilih Pelanggan").setItems(options,(d,i)->{JSONObject o=customers.optJSONObject(i);if(o!=null){name.setText(o.optString("name"));meter.setText(o.optString("meter"));}}).setNegativeButton("Batal",null).show();
  }
  void customerPage(){
    panel();header("Daftar Pelanggan");button("＋ Tambah Pelanggan",()->editCustomer(-1,true));
    if(customers.length()==0)label("Belum ada pelanggan tersimpan.",16);
    for(int i=0;i<customers.length();i++){
      final int index=i;JSONObject o=customers.optJSONObject(i);if(o==null)continue;
      button("👤 "+o.optString("name")+"\n"+o.optString("meter"),()->new AlertDialog.Builder(this).setTitle(o.optString("name"))
        .setItems(new String[]{"Gunakan untuk transaksi","Salin Nomor Pelanggan","Edit pelanggan","Hapus pelanggan"},(d,which)->{
          if(which==0){form();name.setText(o.optString("name"));meter.setText(o.optString("meter"));}
          if(which==1){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Nomor pelanggan PLN",o.optString("meter")));toast("Nomor pelanggan disalin");}
          if(which==2)editCustomer(index,true);
          if(which==3)new AlertDialog.Builder(this).setTitle("Hapus pelanggan?")
            .setMessage("Hanya menghapus dari daftar pelanggan. Riwayat transaksi tetap tersimpan.")
            .setPositiveButton("Hapus",(dialog,w)->{deleteCustomer(index);customerPage();})
            .setNegativeButton("Batal",null).show();
        }).show());
    }
    button("Kembali",()->home());
  }
  void editCustomer(int index,boolean returnToList){
    JSONObject old=index>=0?customers.optJSONObject(index):null;
    LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(dp(20),dp(8),dp(20),0);
    EditText n=new EditText(this);n.setSingleLine(true);n.setHint("Nama pelanggan");n.setInputType(1);if(old!=null)n.setText(old.optString("name"));layout.addView(n);
    EditText m=new EditText(this);m.setSingleLine(true);m.setHint("Nomor meter / ID PLN");m.setInputType(2);if(old!=null)m.setText(old.optString("meter"));layout.addView(m);
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle(index<0?"Tambah Pelanggan":"Edit Pelanggan").setView(layout)
      .setPositiveButton("Simpan",null).setNegativeButton("Batal",null).create();
    dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
      String nv=n.getText().toString().trim(),mv=m.getText().toString().trim();
      if(nv.isEmpty()||mv.isEmpty()){toast("Nama dan nomor meter wajib diisi");return;}
      int existing=customerIndex(mv);
      if(existing>=0&&existing!=index){toast("Nomor meter sudah terdaftar");return;}
      if(index>=0&&old!=null&&!mv.equals(old.optString("meter")))deleteCustomer(index);
      saveCustomer(nv,mv);dialog.dismiss();
      if(returnToList)customerPage();else{if(name!=null&&meter!=null){name.setText(nv);meter.setText(mv);}}
    }));
    dialog.show();
  }
  void store(){String t=val(token).replace(" ","");if(val(name).isEmpty()||val(meter).isEmpty()){toast("Isi nama dan nomor meter");return;}if(!t.matches("[0-9]{20}")){toast("Token harus 20 digit angka");return;}
    try{JSONObject o=new JSONObject();String a=amounts[nominal.getSelectedItemPosition()];o.put("name",val(name));o.put("meter",val(meter));o.put("token",t);o.put("amount",a);o.put("price",getPrice(a));o.put("date",new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.getDefault()).format(new Date()));records.put(o);saveCustomer(val(name),val(meter));save();lastReceipt=receipt(o);new AlertDialog.Builder(this).setTitle("Berhasil disimpan").setMessage(lastReceipt).setPositiveButton("Cetak", (d,w)->print()).setNegativeButton("Selesai",(d,w)->home()).show();}catch(Exception e){toast("Gagal menyimpan");}
  }
  String receipt(JSONObject o){return "IING STD TOKEN LISTRIK\n------------------------------\nNama: "+o.optString("name")+"\nNo Meter: "+o.optString("meter")+"\nNominal: "+money(o.optString("amount"))+"\nHarga: "+money(getPrice(o.optString("amount")))+"\nTanggal: "+o.optString("date")+"\nTOKEN:\n"+o.optString("token")+"\n------------------------------\nSimpan nomor token Anda\n";}
  void pricePage(){panel();header("Atur Daftar Harga");for(String a:amounts){label("Token "+money(a),16);EditText e=field("Harga jual",2);e.setText(getPrice(a));button("Simpan harga "+money(a),()->{try{long p=Long.parseLong(val(e));if(p<0)throw new Exception();prices.put(a,String.valueOf(p));save();toast("Harga tersimpan");}catch(Exception x){toast("Masukkan harga yang valid");}});}button("Kembali",()->home());}
  void history(){panel();header("Riwayat Transaksi");EditText search=field("Cari nama / nomor meter",1);LinearLayout list=new LinearLayout(this);list.setOrientation(1);root.addView(list);Runnable render=()->{list.removeAllViews();String q=val(search).toLowerCase();for(int i=records.length()-1;i>=0;i--){JSONObject o=records.optJSONObject(i);if(o==null)continue;if(!(o.optString("name")+" "+o.optString("meter")).toLowerCase().contains(q))continue;Button b=new Button(this);b.setAllCaps(false);b.setText(o.optString("name")+" • "+money(o.optString("amount"))+"\n"+o.optString("date"));list.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Detail token").setMessage(receipt(o)).setPositiveButton("Cetak Ulang Struk",(d,w)->{lastReceipt=receipt(o);print();}).setNeutralButton("Salin Token",(d,w)->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Token PLN",o.optString("token")));toast("Token disalin");}).setNegativeButton("Tutup",null).show());}};search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render.run();}public void afterTextChanged(android.text.Editable e){}});render.run();button("Kembali",()->home());}
  // Black-and-white lightning emblem printed as ESC/POS raster graphics (58mm compatible).
  void printLogo(OutputStream out) throws Exception {
    final int width=96,height=96;
    Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
    Canvas canvas=new Canvas(bitmap);canvas.drawColor(Color.WHITE);
    Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5);
    canvas.drawCircle(48,48,43,paint);
    paint.setStyle(Paint.Style.FILL);
    Path bolt=new Path();bolt.moveTo(54,9);bolt.lineTo(24,53);bolt.lineTo(44,53);bolt.lineTo(38,87);bolt.lineTo(76,39);bolt.lineTo(53,39);bolt.close();canvas.drawPath(bolt,paint);
    int bytesPerRow=width/8;
    out.write(new byte[]{27,97,1,29,118,48,0,(byte)bytesPerRow,0,(byte)(height&255),(byte)(height>>8)});
    for(int y=0;y<height;y++)for(int x=0;x<width;x+=8){
      int bits=0;
      for(int k=0;k<8;k++){int color=bitmap.getPixel(x+k,y);int lum=(Color.red(color)+Color.green(color)+Color.blue(color))/3;if(lum<128)bits|=(128>>k);}
      out.write(bits);
    }
    out.write(10);out.write(new byte[]{27,97,0});bitmap.recycle();
  }
  void styledLine(OutputStream out,String line,int mode,int align) throws Exception {
    out.write(new byte[]{27,97,(byte)align,27,33,(byte)mode});
    out.write((line+"\n").getBytes("UTF-8"));
    out.write(new byte[]{27,33,0,27,97,0});
  }
  void printReceipt(OutputStream out,String data) throws Exception {
    out.write(new byte[]{27,64});
    // Raster logo disabled for printer compatibility.
    // Print text only.
    for(String line:data.split("\\n")){
      if(line.startsWith("IING STD TOKEN")) {
        styledLine(out,"*** IING STD ***",0x08,1);
        styledLine(out,"TOKEN LISTRIK",0x08,1);
      } else if(line.startsWith("Nama: ")){
        styledLine(out,"NAMA PELANGGAN",0x08,0);
        String n=line.substring(6);
        // Bold double-height: long customer names still fit the 58mm width.
        styledLine(out,n,0x18,0);
      } else if(line.equals("TOKEN:")){
        styledLine(out,"NOMOR TOKEN PLN",0x08,1);
      } else if(line.startsWith("No Meter: ") ||
                line.startsWith("Nominal: ") ||
                line.startsWith("Harga: ") ||
                line.startsWith("Tanggal: ")){
        // Bold only; keep the original font size and left alignment.
        styledLine(out,line,0x08,0);
      } else if(line.matches("[0-9]{20}")){
        // Double-width, double-height, bold token digits with four-digit groups.
        // Two groups (9 characters including space) fit 58mm at double width.
        styledLine(out,line.substring(0,4)+" "+line.substring(4,8),0x38,1);
        styledLine(out,line.substring(8,12)+" "+line.substring(12,16),0x38,1);
        styledLine(out,line.substring(16,20),0x38,1);
      } else {
        styledLine(out,line,0,0);
      }
    }
    out.write(new byte[]{10,10,10});
    out.flush();
  }
  void openBluetoothSettings(String message){
    new AlertDialog.Builder(this).setTitle("Hubungkan printer DIGIT UP")
      .setMessage(message+"\\n\\n1. Nyalakan printer.\\n2. Buka pengaturan Bluetooth dan pasangkan printer.\\n3. Kembali ke aplikasi, lalu tekan Cetak lagi.\\n\\nTransaksi yang sudah disimpan tetap aman.")
      .setPositiveButton("Buka Pengaturan Bluetooth",(d,w)->{
        try{startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(Exception e){toast("Tidak bisa membuka pengaturan Bluetooth");}
      }).setNegativeButton("Nanti",null).show();
  }
  void print(){
    if(lastReceipt.isEmpty()){toast("Belum ada struk");return;}
    if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
      requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},10);
      toast("Izinkan perangkat terdekat lalu coba cetak lagi");return;
    }
    BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
    if(adapter==null){toast("Bluetooth tidak tersedia");return;}
    try{
      if(!adapter.isEnabled()){openBluetoothSettings("Bluetooth HP belum aktif.");return;}
      Set<BluetoothDevice> paired=adapter.getBondedDevices();
      if(paired==null||paired.isEmpty()){openBluetoothSettings("Printer belum dipasangkan.");return;}
      ArrayList<BluetoothDevice> devices=new ArrayList<>(paired);
      String saved=getPreferences(0).getString("printer_mac","");
      for(BluetoothDevice d:devices){
        if(!saved.isEmpty()&&saved.equals(d.getAddress())){sendToPrinter(adapter,d,lastReceipt);return;}
      }
      choosePrinter(adapter,devices);
    }catch(SecurityException e){toast("Izin Bluetooth belum diberikan");}
  }
  void choosePrinter(BluetoothAdapter adapter,ArrayList<BluetoothDevice> devices){
    String[] names=new String[devices.size()];
    for(int i=0;i<devices.size();i++){
      BluetoothDevice d=devices.get(i);
      String n=d.getName();
      names[i]=(n==null||n.isEmpty()?"Perangkat Bluetooth":n)+" ("+d.getAddress()+")";
    }
    new AlertDialog.Builder(this).setTitle("Pilih printer untuk disimpan")
      .setItems(names,(dialog,i)->{
        BluetoothDevice selected=devices.get(i);
        getPreferences(0).edit().putString("printer_mac",selected.getAddress()).apply();
        sendToPrinter(adapter,selected,lastReceipt);
      })
      .setNeutralButton("Pengaturan Bluetooth",(dialog,w)->startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)))
      .setNegativeButton("Batal",null).show();
  }
  void printerSettings(){
    if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
      requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},10);return;
    }
    BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
    if(adapter==null){toast("Bluetooth tidak tersedia");return;}
    try{
      Set<BluetoothDevice> paired=adapter.getBondedDevices();
      if(paired==null||paired.isEmpty()){openBluetoothSettings("Belum ada printer yang dipasangkan.");return;}
      choosePrinterOnly(new ArrayList<>(paired));
    }catch(SecurityException e){toast("Izin Bluetooth diperlukan");}
  }
  void choosePrinterOnly(ArrayList<BluetoothDevice> devices){
    String[] names=new String[devices.size()];
    for(int i=0;i<devices.size();i++){BluetoothDevice d=devices.get(i);names[i]=d.getName()+" ("+d.getAddress()+")";}
    new AlertDialog.Builder(this).setTitle("Ganti printer otomatis").setItems(names,(dialog,i)->{
      getPreferences(0).edit().putString("printer_mac",devices.get(i).getAddress()).apply();
      toast("Printer disimpan. Cetakan berikutnya otomatis.");
    }).setNegativeButton("Batal",null).show();
  }
  void sendToPrinter(BluetoothAdapter adapter,BluetoothDevice device,String data){
    toast("Mengirim struk ke printer...");
    new Thread(()->{
      BluetoothSocket socket=null;
      try{
        socket=device.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));
        socket.connect();
        OutputStream out=socket.getOutputStream();
        // A single receipt is small; flush once, then allow the printer buffer to drain.
        printReceipt(out,data);
        Thread.sleep(1500);
        runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Data cetak terkirim")
          .setMessage("Struk sudah dikirim ke "+device.getName()+". Apakah kertas tercetak dengan benar?")
          .setPositiveButton("Sudah",null)
          .setNegativeButton("Belum",(d,w)->new AlertDialog.Builder(this).setTitle("Periksa printer")
            .setMessage("Periksa kertas, daya printer, dan apakah printer dipakai aplikasi lain. Kamu juga bisa mengganti printer tersimpan.")
            .setPositiveButton("Ganti Printer",(dd,ww)->printerSettings()).setNegativeButton("Tutup",null).show())
          .show());
      }catch(Exception e){
        String message=e.getMessage();
        runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Gagal mengirim struk")
          .setMessage(message==null?"Koneksi printer gagal":message)
          .setPositiveButton("Ganti Printer",(d,w)->printerSettings())
          .setNegativeButton("Tutup",null).show());
      }finally{try{if(socket!=null)socket.close();}catch(Exception ignored){}}
    }).start();
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}