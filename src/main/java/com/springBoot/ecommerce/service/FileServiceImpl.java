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

        if (file.isEmpty() || file.getSize() > 2L * 1024 * 1024)
            throw new com.springBoot.ecommerce.Exceptions.APIException("Invalid image size");
        byte[] data = file.getBytes();
        String ext;
        if (data.length > 8 && java.util.HexFormat.of().formatHex(data,0,8).equals("89504e470d0a1a0a")
                && "image/png".equals(file.getContentType())) ext = ".png";
        else if (data.length > 3 && java.util.HexFormat.of().formatHex(data,0,3).equals("ffd8ff")
                && "image/jpeg".equals(file.getContentType())) ext = ".jpg";
        else throw new com.springBoot.ecommerce.Exceptions.APIException("Expected PNG or JPEG");
        // Check dimensions before decoding to bound pixel memory. Drop embedded metadata.
        try (var stream = new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(data))) {
            var readers = javax.imageio.ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException();
            var reader = readers.next();
            try {
                reader.setInput(stream,true,true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 8_000_000) throw new IOException();
                var output = new java.io.ByteArrayOutputStream();
                if (!javax.imageio.ImageIO.write(reader.read(0),ext.substring(1),output)
                        || output.size() > 2 * 1024 * 1024) throw new IOException();
                data = output.toByteArray();
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException malformed) {
            throw new com.springBoot.ecommerce.Exceptions.APIException("Invalid or oversized image");
        }
        String fileName = UUID.randomUUID() + ext;
        Files.write(Files.createDirectories(Paths.get(path)).resolve(fileName),data);
        return fileName;
    }
}
