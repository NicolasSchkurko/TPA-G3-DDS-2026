FROM rabbitmq:3-management

# El plugin consistent-hash no viene habilitado en la imagen; la variable
# RABBITMQ_SERVER_ADDITIONAL_ERL_ARGS no alcanza porque enabled_plugins la pisa.
RUN rabbitmq-plugins enable --offline rabbitmq_consistent_hash_exchange

# Exporter de Prometheus en :15692 (solo red interna; no se publica al host).
# Permite scrapear colas, consumers y mensajes ready/unacked desde Prometheus.
RUN rabbitmq-plugins enable --offline rabbitmq_prometheus
