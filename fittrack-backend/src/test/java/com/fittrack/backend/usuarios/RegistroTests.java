package com.fittrack.backend.usuarios;

import java.sql.SQLException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegistroTests {
    private UsuarioRepository usuarios;
    private RolRepository roles;
    private PasswordEncoder encoder;
    private MockMvc mvc;

    @BeforeEach
    void preparar() throws Exception {
        usuarios = mock(UsuarioRepository.class);
        roles = mock(RolRepository.class);
        encoder = new PasswordConfig().passwordEncoder();
        Rol rol = new Rol();
        rol.setNombre("USUARIO");
        when(roles.findByNombre("USUARIO")).thenReturn(Optional.of(rol));
        when(usuarios.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        mvc = MockMvcBuilders.standaloneSetup(new UsuarioController(
                new UsuarioService(usuarios, roles, encoder, new PasswordBlocklistService(), mock(VerificacionCorreoService.class)), mock(VerificacionCorreoService.class))).build();
    }

    private org.springframework.test.web.servlet.ResultActions registrar(String correo, String clave) throws Exception {
        return mvc.perform(post("/api/v1/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + correo + "\",\"contrasena\":\"" + clave + "\"}"));
    }

    @Test
    void registraNormalizaYProtegeContrasena() throws Exception {
        registrar(" Usuario@Ejemplo.com ", "claveSegura12345!")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.correo").value("usuario@ejemplo.com"))
                .andExpect(jsonPath("$.rol").value("USUARIO"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.correoVerificado").value(false))
                .andExpect(jsonPath("$.contrasena").doesNotExist())
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist())
                .andExpect(jsonPath("$.contrasena_hash").doesNotExist());
        var captor = org.mockito.ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).saveAndFlush(captor.capture());
        assertTrue(encoder.matches("claveSegura12345!", captor.getValue().getContrasenaHash()));
        assertNotEquals("claveSegura12345!", captor.getValue().getContrasenaHash());
        verify(usuarios).existsByCorreoIgnoreCase("usuario@ejemplo.com");
    }

    @Test
    void duplicadoIgnoraMayusculas() throws Exception {
        when(usuarios.existsByCorreoIgnoreCase("usuario@ejemplo.com")).thenReturn(true);
        registrar("Usuario@Ejemplo.com", "claveSegura12345!").andExpect(status().isConflict());
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test
    void claveCorta() throws Exception { invalido("usuario@ejemplo.com", "1234567"); }
    @Test
    void claveLarga() throws Exception { invalido("usuario@ejemplo.com", "a".repeat(129)); }
    @Test
    void claveUnicodeSupera72Bytes() throws Exception { registrar("usuario@ejemplo.com", "ñ".repeat(37) + "A1!").andExpect(status().isCreated()); }
    @Test
    void emailInvalido() throws Exception { invalido("sin-arroba", "claveSegura12345!"); }
    @Test
    void emailLargo() throws Exception { invalido("a".repeat(140) + "@ejemplo.com", "claveSegura12345!"); }
    @Test
    void camposAusentes() throws Exception {
        mvc.perform(post("/api/v1/usuarios/registro").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(usuarios, roles);
    }
    @Test
    void rolAusente() throws Exception {
        when(roles.findByNombre("USUARIO")).thenReturn(Optional.empty());
        registrar("usuario@ejemplo.com", "claveSegura12345!").andExpect(status().isInternalServerError());
        verify(usuarios, never()).saveAndFlush(any());
    }
    @Test
    void rolInactivo() throws Exception {
        Rol rol = new Rol();
        rol.setNombre("USUARIO");
        rol.setActivo(false);
        when(roles.findByNombre("USUARIO")).thenReturn(Optional.of(rol));
        registrar("usuario@ejemplo.com", "claveSegura12345!").andExpect(status().isInternalServerError());
        verify(usuarios, never()).saveAndFlush(any());
    }
    @Test
    void carreraUniqueDevuelve409SinDetallesSql() throws Exception {
        when(usuarios.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("privado",
                new SQLException("privado", "23505")));
        registrar("usuario@ejemplo.com", "claveSegura12345!").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El correo ya esta registrado."));
    }
    @Test
    void otraRestriccionNoSeConfundeConDuplicado() throws Exception {
        when(usuarios.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("privado",
                new SQLException("privado", "23503")));
        registrar("usuario@ejemplo.com", "claveSegura12345!").andExpect(status().isInternalServerError());
    }
    @Test
    void camposAdministrativosNoDeterminanRegistro() throws Exception {
        mvc.perform(post("/api/v1/usuarios/registro").contentType(MediaType.APPLICATION_JSON).content("""
                {"correo":"usuario@ejemplo.com","contrasena":"claveSegura12345!",
                 "id_rol":2,"estado":"BLOQUEADO","correo_verificado":true}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("USUARIO"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.correoVerificado").value(false));
    }
    @Test
    void toStringNoExponeClave() {
        assertFalse(new RegistroRequest("usuario@ejemplo.com", "secreto123").toString().contains("secreto123"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minusculas12345!", "MAYUSCULAS12345!", "SinNumerosLargos!", "SinEspecial12345"})
    void registroRechazaComposicionIncompleta(String clave) throws Exception {
        invalido("usuario@ejemplo.com", clave);
    }

    private void invalido(String correo, String clave) throws Exception {
        registrar(correo, clave).andExpect(status().isBadRequest());
        verifyNoInteractions(usuarios, roles);
    }
}
