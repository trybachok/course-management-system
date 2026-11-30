package org.rybachok;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Hello world!
 *
 */
@SpringBootApplication
public class CourseManagementApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(
                CourseManagementApplication.class
        );
        application.run(args);
    }
}
