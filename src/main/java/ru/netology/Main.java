package ru.netology;

import java.io.*;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

public class Main {
  public static void main(String[] args) {
      Server server = new Server("myServer");

          // Запускаем сервер
      server.start();

      System.out.println("Сервер запущен на порту 9999");
  }
}


