package me.hsgamer.topper.pumpkin.manager;

import java.util.UUID;
import java.util.function.BiFunction;

import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.query.core.QueryResult;
import me.hsgamer.topper.query.forward.QueryForward;
import me.hsgamer.topper.query.forward.QueryForwardContext;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;

public class QueryManager extends QueryForward<UUID, QueryForwardContext<UUID>> {
    private final TopperPlugin plugin;

    public QueryManager(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        addContext(new QueryForwardContext<UUID>() {
            @Override
            public String getName() {
                return NumberTopHolder.GROUP;
            }

            @Override
            public BiFunction<UUID, String, QueryResult> getQuery() {
                return plugin.getTemplate().getTopQueryManager();
            }
        });
    }

    public void disable() {
        clearContexts();
        clearForwarders();
    }
}
