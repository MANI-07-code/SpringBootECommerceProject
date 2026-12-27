package com.springBoot.ecommerce.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileServiceImpl implements FileService{

    @Override
    public String uploadImage(String path, MultipartFile file) throws IOException {

        byte[] data = file.getBytes();
        String ext;
        if (data.length > 8 && java.util.HexFormat.of().formatHex(data,0,8).equals("89504e470d0a1a0a")
                && "image/png".equals(file.getContentType())) ext = ".png";
        else if (data.length > 3 && java.util.HexFormat.of().formatHex(data,0,3).equals("ffd8ff")
                && "image/jpeg".equals(file.getContentType())) ext = ".jpg";
        else throw new com.springBoot.ecommerce.Exceptions.APIException("Expected PNG or JPEG");
        String fileName = UUID.randomUUID() + ext;
        Files.write(Files.createDirectories(Paths.get(path)).resolve(fileName),data);
        return fileName;
    }
}
