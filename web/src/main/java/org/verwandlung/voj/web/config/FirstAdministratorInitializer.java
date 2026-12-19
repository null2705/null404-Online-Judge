/* Verwandlung Online Judge - A cross-platform judge online system
 * Copyright (C) 2014-2026 Haozhe Xie <root@haozhexie.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.verwandlung.hweb.config;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import org.verwandlung.hweb.service.UserService;

/**
 * Creates the first administrator of a new installation when the application starts and no
 * administrator exists, and prints its random password once: there is no default account to
 * guess. The password goes to the standard output only (the container log of the Docker image),
 * never to the log files, which are kept and may be read by others.
 *
 * <p>It warns on every start while the administrator of the sample data is left with its known
 * password, which the Docker image of 1.0.2 and earlier loaded into every installation.
 *
 * @author Haozhe Xie
 */
@Component
public class FirstAdministratorInitializer implements ApplicationRunner {
  /* (non-Javadoc)
   * @see org.springframework.boot.ApplicationRunner#run(org.springframework.boot.ApplicationArguments)
   */
  @Override
  public void run(ApplicationArguments args) {
    String adminUsername = System.getenv("VOJ_ADMIN_USERNAME");
    String adminPassword = System.getenv("VOJ_ADMIN_PASSWORD");
    String[] credentials = null;
    boolean adminEnvironmentConfigured = adminUsername != null || adminPassword != null;
    if (adminEnvironmentConfigured) {
      if (adminUsername == null
          || adminUsername.isBlank()
          || adminPassword == null
          || adminPassword.isBlank()) {
        LOGGER.error(
            "VOJ_ADMIN_USERNAME and VOJ_ADMIN_PASSWORD must both be set and non-empty. "
                + "A randomly generated first administrator will be used if none exists.");
      } else {
        UserService.AdministratorAccountProvision provision =
            userService.provisionAdministratorAccount(adminUsername, adminPassword);
        if (provision == UserService.AdministratorAccountProvision.CREATED
            || provision == UserService.AdministratorAccountProvision.PASSWORD_SET
            || provision == UserService.AdministratorAccountProvision.UNCHANGED) {
          LOGGER.info(
              "The configured administrator account '{}' is {}. Remove VOJ_ADMIN_USERNAME and "
                  + "VOJ_ADMIN_PASSWORD from the service environment after confirming login.",
              adminUsername,
              provision.name().toLowerCase().replace('_', ' '));
        } else {
          LOGGER.error(
              "Could not provision the configured administrator account '{}': {}. "
                  + "Check the username (6-16 characters, starts with a letter, then letters, "
                  + "digits or underscores) and password (6-64 characters), and make sure the "
                  + "username is not already used by a non-administrator.",
              adminUsername,
              provision);
        }
      }
      if (adminUsername == null
          || adminUsername.isBlank()
          || adminPassword == null
          || adminPassword.isBlank()
          || userService.provisionAdministratorAccount(adminUsername, adminPassword)
              == UserService.AdministratorAccountProvision.USERNAME_ILLEGAL
          || userService.provisionAdministratorAccount(adminUsername, adminPassword)
              == UserService.AdministratorAccountProvision.PASSWORD_ILLEGAL
          || userService.provisionAdministratorAccount(adminUsername, adminPassword)
              == UserService.AdministratorAccountProvision.NOT_AN_ADMINISTRATOR) {
        credentials = userService.createFirstAdministratorIfNone();
      }
    } else {
      credentials = userService.createFirstAdministratorIfNone();
    }
    if (credentials != null) {
      LOGGER.warn(
          "No administrator existed, so one was created: {}. Its password is on the standard"
              + " output.",
          credentials[0]);
      System.out.printf(
          "%nNo administrator existed, so one was created: username '%s', password '%s'. Sign in"
              + " and change the password; it is not shown again.%n%n",
          credentials[0],
          credentials[1]);
      System.out.flush();
    }
    // A temporary runtime environment variable lets the deployment owner recover the
    // existing root account. Never print the supplied password; remove the variable after
    // the successful deployment so it is not applied again on later restarts.
    String resetPassword = System.getenv("VOJ_ADMIN_RESET_PASSWORD");
    if (resetPassword != null && !resetPassword.isBlank()) {
      if (userService.resetRootAdministratorPassword(resetPassword)) {
        System.out.println(
            "The root administrator password was reset. Remove VOJ_ADMIN_RESET_PASSWORD"
                + " from the service environment now.");
      } else {
        LOGGER.error(
            "VOJ_ADMIN_RESET_PASSWORD was supplied, but the root administrator could not be"
                + " reset. Check that the password is 6 to 64 characters and root is an"
                + " administrator.");
      }
    }
    if (userService.isDemoAdministratorLeft()) {
      LOGGER.warn(
          "The administrator root has the password root of the sample data (sql/demo.sql), which"
              + " every Docker installation of VOJ 1.0.2 and earlier loaded: unless this site is"
              + " only for trying VOJ out, change it, and delete the other sample accounts.");
    }
  }

  /** The autowired UserService object. */
  @Autowired private UserService userService;

  /** The logger. */
  private static final Logger LOGGER = LogManager.getLogger(FirstAdministratorInitializer.class);
}
