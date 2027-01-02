package devintel;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class DevIntel {
  public static void main(String[] args) {
    SpringApplication.run(DevIntel.class, args);
  }
}
