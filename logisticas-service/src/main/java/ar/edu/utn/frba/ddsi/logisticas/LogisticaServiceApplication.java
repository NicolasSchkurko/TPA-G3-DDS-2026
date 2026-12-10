package ar.edu.utn.frba.ddsi.logisticas;

import ar.edu.utn.frba.ddsi.logisticas.mongodb.MongoDBConnection;
import com.mongodb.client.MongoDatabase;
import io.github.cdimascio.dotenv.Dotenv;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LogisticaServiceApplication {

  private static final Logger log = LoggerFactory.getLogger(LogisticaServiceApplication.class);

  public static void main(String[] args) {

    Dotenv dotenv = Dotenv.configure()
            .directory("./logisticas-service")
            .ignoreIfMissing()
            .load();

    dotenv.entries().forEach(entrada -> {
      if (System.getProperty(entrada.getKey()) == null
              && System.getenv(entrada.getKey()) == null) {
        System.setProperty(entrada.getKey(), entrada.getValue());
      }
    });

    ConfigurableApplicationContext context =
            SpringApplication.run(LogisticaServiceApplication.class, args);

    try {
      MongoDBConnection conexion =
              context.getBean(MongoDBConnection.class);

      MongoDatabase database = conexion.getDatabase();

      database.runCommand(new Document("ping", 1));

      log.info("Conexión a MongoDB exitosa.");

    } catch (Exception e) {
      log.warn("No se pudo conectar con MongoDB: {}", e.getMessage(), e);
    }
  }
}