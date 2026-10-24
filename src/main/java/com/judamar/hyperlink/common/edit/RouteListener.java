package com.judamar.hyperlink.common.edit;

import com.judamar.hyperlink.common.model.Route;

/** Told after every successful write of {@link RouteService}; failed or rejected operations report nothing. */
public interface RouteListener {
    RouteListener NONE = new RouteListener() {};

    default void saved(Route route) {}

    default void deleted(Route route) {}
}
