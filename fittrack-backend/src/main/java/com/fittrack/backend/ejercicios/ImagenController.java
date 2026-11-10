package com.fittrack.backend.ejercicios;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;
import org.springframework.web.server.ResponseStatusException;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;

@RestController
@RequestMapping("/api/v1/ejercicios/{id}")
public class ImagenController {
    private final ImagenService service;
    public ImagenController(ImagenService service) { this.service=service; }
    @PostMapping(value="/imagen",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@RequestPart("archivo") MultipartFile file) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("recursoUrl",service.upload(u.idUsuario(),id,file)));
    }
    @GetMapping("/imagenes/{name}") public ResponseEntity<byte[]> read(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@PathVariable String name) {
        var image=service.read(u.idUsuario(),id,name);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").contentType(MediaType.parseMediaType(image.tipo())).body(image.bytes());
    }
    @DeleteMapping("/imagen") public ResponseEntity<?> delete(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) {
        service.delete(u.idUsuario(),id);return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @ExceptionHandler(ResponseStatusException.class) public ProblemDetail error(ResponseStatusException e) { var problem=ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason());
        if(e instanceof ImagenService.ImagenException image) problem.setProperty("codigo",image.codigo);
        return problem; }
    @ExceptionHandler(MaxUploadSizeExceededException.class) public ProblemDetail size() { return ProblemDetail.forStatusAndDetail(HttpStatus.PAYLOAD_TOO_LARGE,"La imagen no debe superar 5 MB."); }
    @ExceptionHandler(MultipartException.class) public ProblemDetail invalid() { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Selecciona un archivo de imagen válido."); }
}
