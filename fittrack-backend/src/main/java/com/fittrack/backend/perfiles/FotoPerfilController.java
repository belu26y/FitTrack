package com.fittrack.backend.perfiles;

import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/perfil/foto")
public class FotoPerfilController {
    private final JdbcTemplate db;

    public FotoPerfilController(JdbcTemplate db) { this.db = db; }

    @GetMapping
    public ResponseEntity<byte[]> consultar(@AuthenticationPrincipal UsuarioResumen usuario) {
        var fotos = db.queryForList("SELECT foto FROM fotografias_perfil WHERE id_usuario=?", byte[].class, usuario.idUsuario());
        if (fotos.isEmpty()) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG)
            .header("X-Content-Type-Options", "nosniff").body(fotos.getFirst());
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> guardar(@AuthenticationPrincipal UsuarioResumen usuario, @RequestPart("archivo") MultipartFile archivo) {
        var foto = optimizar(archivo);
        db.update("""
            INSERT INTO fotografias_perfil(id_usuario,foto) VALUES (?,?)
            ON CONFLICT(id_usuario) DO UPDATE SET foto=EXCLUDED.foto
            """, usuario.idUsuario(), foto);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> eliminar(@AuthenticationPrincipal UsuarioResumen usuario) {
        db.update("DELETE FROM fotografias_perfil WHERE id_usuario=?", usuario.idUsuario());
        return ResponseEntity.noContent().build();
    }

    static byte[] optimizar(MultipartFile archivo) {
        if (archivo.isEmpty() || archivo.getSize() > 5 * 1024 * 1024) throw invalida();
        try (var input = archivo.getInputStream(); var stream = new MemoryCacheImageInputStream(input)) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalida();
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase("JPEG") && !reader.getFormatName().equalsIgnoreCase("PNG"))
                    throw invalida();
                reader.setInput(stream, true, true);
                int ancho = reader.getWidth(0), alto = reader.getHeight(0);
                if (ancho < 1 || alto < 1 || ancho > 4096 || alto > 4096 || (long) ancho * alto > 12_000_000)
                    throw invalida();
                var origen = reader.read(0);
                double escala = Math.min(1, 256.0 / Math.max(ancho, alto));
                var salida = new BufferedImage(Math.max(1, (int) (ancho * escala)),
                    Math.max(1, (int) (alto * escala)), BufferedImage.TYPE_INT_RGB);
                var dibujo = salida.createGraphics();
                try {
                    dibujo.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    dibujo.drawImage(origen, 0, 0, salida.getWidth(), salida.getHeight(), Color.WHITE, null);
                } finally {
                    dibujo.dispose();
                }
                var bytes = new ByteArrayOutputStream();
                if (!ImageIO.write(salida, "jpeg", bytes) || bytes.size() > 262144) throw invalida();
                return bytes.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw invalida();
        }
    }

    private static ResponseStatusException invalida() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una fotografía JPEG o PNG válida.");
    }
}
