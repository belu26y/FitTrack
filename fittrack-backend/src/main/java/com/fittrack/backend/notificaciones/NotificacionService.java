package com.fittrack.backend.notificaciones;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Transactional(readOnly=true)
public class NotificacionService {
    private final NotificacionRepository repository;
    public NotificacionService(NotificacionRepository repository) { this.repository=repository; }
    public long unread(long user) { return repository.unread(user); }
    public boolean recuperacionActiva(long usuario) { return repository.recuperacionActiva(usuario); }
    @Transactional public void guardarRecuperacion(long usuario,boolean activa) { repository.guardarRecuperacion(usuario,activa); }
    public NotificacionRepository.Pagina list(long user,int page,int size) { return repository.list(user,page,size); }
    @Transactional public void read(long user,long id) { repository.read(user,id); }
    @Transactional public void readAll(long user) { repository.readAll(user); }
}
