package com.fittrack.backend.ejercicios;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImagenService {
    static final long MAX=5L*1024*1024;
    private final EjercicioRepository ejercicios;
    private final JdbcTemplate db;
    private final Path root;
    public ImagenService(EjercicioRepository ejercicios,JdbcTemplate db,@Value("${fittrack.upload.directory:./data/exercise-images}") String directory) {
        this.ejercicios=ejercicios;this.db=db;this.root=Path.of(directory).toAbsolutePath().normalize();
    }
    public record Imagen(byte[] bytes,String tipo) {}
    private void owner(long user,long id) {
        var e=ejercicios.propio(id,user).orElseThrow(EjercicioService::ausente);
        if(!e.activo) throw EjercicioService.ausente();
    }
    static final class ImagenException extends ResponseStatusException {
        final String codigo;
        ImagenException(HttpStatus status,String codigo,String mensaje) { super(status,mensaje);this.codigo="IMAGEN_"+codigo; }
    }
    private static ResponseStatusException invalid() { return new ImagenException(HttpStatus.BAD_REQUEST,"FORMATO","Selecciona una imagen JPG, PNG o WEBP estática válida."); }
    private Path file(String name) {
        if(!name.matches("[a-f0-9-]{36}\\.(jpg|png|webp)")) throw EjercicioService.ausente();
        Path p=root.resolve(name).normalize();
        if(!p.startsWith(root)) throw EjercicioService.ausente();
        return p;
    }
    private static void dimensions(long width,long height) { if(width<1 || height<1 || width*height>16_000_000) throw new ImagenException(HttpStatus.BAD_REQUEST,"DIMENSIONES","La imagen debe tener como máximo 16 megapíxeles."); }
    static String validate(MultipartFile input) throws IOException {
        if(input.isEmpty()) throw invalid();
        if(input.getSize()>MAX) throw new ImagenException(HttpStatus.PAYLOAD_TOO_LARGE,"TAMANO","La imagen no debe superar 5 MB.");
        String name=Optional.ofNullable(input.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if(name.contains("/") || name.contains("\\") || name.contains("..")) throw invalid();
        String ext=name.substring(name.lastIndexOf('.')+1); if(ext.equals("jpeg")) ext="jpg";
        String mime=Map.of("jpg","image/jpeg","png","image/png","webp","image/webp").get(ext);
        if(mime==null || !mime.equals(input.getContentType())) throw invalid();
        byte[] data=input.getBytes();
        if(ext.equals("webp")) validateWebp(data);
        else try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers=ImageIO.getImageReaders(stream); if(!readers.hasNext()) throw invalid();
            var reader=readers.next();
            try { reader.setInput(stream);String actual=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!(ext.equals("jpg") && actual.equals("jpeg") || ext.equals("png") && actual.equals("png"))) throw invalid();
                dimensions(reader.getWidth(0),reader.getHeight(0)); if(reader.read(0)==null) throw invalid();
            } finally { reader.dispose(); }
        } catch(IOException | IllegalArgumentException e) { throw invalid(); }
        return ext;
    }
    private static long uint(byte[] b,int p,int n) { long value=0;for(int i=0;i<n;i++)value|=(long)(b[p+i]&255)<<(8*i);return value; }
    private static String tag(byte[] b,int p) { return new String(b,p,4,java.nio.charset.StandardCharsets.US_ASCII); }
    // Validate the RIFF container and image headers; WEBP bitstreams are decoded by the browser.
    private static void validateWebp(byte[] b) {
        if(b.length<26 || !tag(b,0).equals("RIFF") || !tag(b,8).equals("WEBP") || uint(b,4,4)!=b.length-8) throw invalid();
        boolean image=false;int p=12;
        while(p+8<=b.length) {
            String type=tag(b,p);long size=uint(b,p+4,4);if(size>b.length-p-8) throw invalid();int start=p+8;
            if(type.equals("ANIM") || type.equals("ANMF")) throw invalid();
            if(type.equals("VP8X")) { if(size!=10 || (b[start]&2)!=0) throw invalid(); dimensions(1+uint(b,start+4,3),1+uint(b,start+7,3)); }
            if(type.equals("VP8 ")) {
                if(size<10 || (b[start]&1)!=0 || (b[start+3]&255)!=157 || (b[start+4]&255)!=1 || (b[start+5]&255)!=42) throw invalid();
                dimensions(uint(b,start+6,2)&16383,uint(b,start+8,2)&16383);image=true;
            }
            if(type.equals("VP8L")) { if(size<5 || (b[start]&255)!=47) throw invalid();long bits=uint(b,start+1,4);dimensions(1+(bits&16383),1+((bits>>14)&16383));image=true; }
            p=start+(int)size+((int)size&1);
        }
        if(!image || p!=b.length) throw invalid();
    }
    @Transactional
    public String upload(long user,long id,MultipartFile input) {
        owner(user,id);
        try {
            String ext=validate(input),name=UUID.randomUUID()+"."+ext,url="/api/v1/ejercicios/"+id+"/imagenes/"+name;
            List<String> old=db.queryForList("SELECT recurso_url FROM ejercicios_multimedia WHERE id_ejercicio=? AND activo AND recurso_url LIKE ?",String.class,id,"/api/v1/ejercicios/"+id+"/imagenes/%");
            if(db.queryForObject("SELECT count(*) FROM ejercicios_multimedia WHERE id_ejercicio=? AND activo",Integer.class,id)-old.size()>=8) throw invalid();
            Files.createDirectories(root);Path target=file(name);try { Files.write(target,input.getBytes(),StandardOpenOption.CREATE_NEW); } catch(IOException failure) { remove(target); throw failure; }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) { if(status!=STATUS_COMMITTED) remove(target);else for(String value:old)remove(file(value.substring(value.lastIndexOf('/')+1))); }
            });
            db.update("UPDATE ejercicios_multimedia SET activo=false WHERE id_ejercicio=? AND recurso_url LIKE ?",id,"/api/v1/ejercicios/"+id+"/imagenes/%");
            db.update("INSERT INTO ejercicios_multimedia(id_ejercicio,tipo,recurso_url,descripcion,orden) VALUES (?,'IMAGEN',?,'',1)",id,url);
            return url;
        } catch(IOException ex) { org.slf4j.LoggerFactory.getLogger(ImagenService.class).warn("Fallo de almacenamiento de imagen: {}",ex.getClass().getSimpleName());
            throw new ImagenException(HttpStatus.INTERNAL_SERVER_ERROR,"ALMACENAMIENTO","No se pudo escribir la imagen en el almacenamiento configurado."); }
    }
    @Transactional
    public Imagen read(long user,long id,String name) {
        owner(user,id);Path path=file(name);String url="/api/v1/ejercicios/"+id+"/imagenes/"+name;
        if(db.queryForObject("SELECT count(*) FROM ejercicios_multimedia WHERE id_ejercicio=? AND recurso_url=? AND activo",Integer.class,id,url)==0 || !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw EjercicioService.ausente();
        try { return new Imagen(Files.readAllBytes(path),name.endsWith(".jpg")?"image/jpeg":name.endsWith(".png")?"image/png":"image/webp"); }
        catch(IOException ex) { throw EjercicioService.ausente(); }
    }
    @Transactional
    public void delete(long user,long id) {
        owner(user,id);
        var urls=db.queryForList("SELECT recurso_url FROM ejercicios_multimedia WHERE id_ejercicio=? AND activo AND recurso_url LIKE ?",String.class,id,"/api/v1/ejercicios/"+id+"/imagenes/%");
        db.update("UPDATE ejercicios_multimedia SET activo=false WHERE id_ejercicio=? AND recurso_url LIKE ?",id,"/api/v1/ejercicios/"+id+"/imagenes/%");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { for(String value:urls)remove(file(value.substring(value.lastIndexOf('/')+1))); }
        });
    }
    private static void remove(Path path) {
        try { Files.deleteIfExists(path); }
        catch(IOException e) { org.slf4j.LoggerFactory.getLogger(ImagenService.class).warn("No se pudo limpiar un archivo de imagen inactivo."); }
    }
}
