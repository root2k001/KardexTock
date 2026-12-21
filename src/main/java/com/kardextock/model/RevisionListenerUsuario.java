package com.kardextock.model;

import com.kardextock.config.UsuarioActual;
import org.hibernate.envers.RevisionListener;

/** Completa cada revisión de auditoría con el usuario que hizo el cambio. */
public class RevisionListenerUsuario implements RevisionListener {

    @Override
    public void newRevision(Object revision) {
        ((Revision) revision).setUsuario(UsuarioActual.nombre());
    }
}
