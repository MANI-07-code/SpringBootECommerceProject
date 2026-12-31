package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Repository.OrderRepository;
import com.springBoot.ecommerce.model.Order;
import com.springBoot.ecommerce.util.AuthUtil;
import java.io.*;
import java.math.BigDecimal;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class InvoiceController {
    private final OrderRepository orders;
    private final AuthUtil auth;

    @GetMapping(value="/api/orders/{id}/invoice",produces="application/pdf")
    @Transactional(readOnly=true)
    public ResponseEntity<byte[]> download(@PathVariable long id, Authentication actor) throws IOException {
        boolean admin=actor.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN"));
        Order order=orders.findById(id).filter(o->admin || o.getEmail().equals(auth.loggedInEmail()))
                .filter(o->Set.of("CONFIRMED","PROCESSING","SHIPPED","OUT_FOR_DELIVERY","DELIVERED").contains(o.getOrderStatus()))
                .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        try (var pdf=new PDDocument(); var data=new ByteArrayOutputStream()) {
            try (var page=new Layout(pdf,id)) {
                page.heading("Order #"+id+"     /     "+order.getOrderDate());
                page.line("Payment     "+order.getPayment().getPaymentMethod()+"   |   "+order.getPayment().getPgStatus());
                page.heading("Delivery address");
                page.line(order.getDeliveryAddress());
                page.heading("Items     /     INR");
                for (var item:order.getOrderItems()) {
                    page.line(item.getProductName());
                    var price=item.getOrderedProductPrice();
                    page.line("    "+item.getQuantity()+" x "+price+" = "+price.multiply(BigDecimal.valueOf(item.getQuantity()))
                            +"    |    Product discount included    "+item.getDiscount()+"%");
                }
                page.heading("Subtotal     "+order.getTotalAmount().add(order.getCouponDiscount()));
                if (order.getCouponCode()!=null) page.line("Coupon "+order.getCouponCode()+"     -"+order.getCouponDiscount());
                page.heading("Order total     INR "+order.getTotalAmount());
                page.line("Purchase summary only. No tax calculation is included.");
            }
            pdf.save(data);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"INV-"+id+".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF).body(data.toByteArray());
        }
    }

    private static class Layout implements AutoCloseable {
        private final PDDocument pdf;
        private final long id;
        private final PDFont regular;
        private final PDFont bold=new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream out;
        private int y;
        Layout(PDDocument pdf,long id) throws IOException {
            this.pdf=pdf;
            this.id=id;
            try (var font=new org.springframework.core.io.ClassPathResource("fonts/NotoSans-Regular.ttf").getInputStream()) {
                regular=PDType0Font.load(pdf,font);
            }
        }
        private void space(int height) throws IOException {
            if (y>=height+52) return;
            close();
            PDPage page=new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            out=new PDPageContentStream(pdf,page);
            out.setNonStrokingColor(new java.awt.Color(20,54,79));
            out.addRect(0,740,596,102);
            out.fill();
            out.setNonStrokingColor(java.awt.Color.WHITE);
            y=780;
            draw("Invoice     /     INV-"+id,bold,21);
            y=700;
            out.setNonStrokingColor(new java.awt.Color(20,54,79));
            out.beginText();
            out.setFont(regular,9);
            out.newLineAtOffset(48,32);
            out.showText("INV-"+id+"     /     Page "+pdf.getNumberOfPages());
            out.endText();
        }
        private void draw(String text,PDFont font,int size) throws IOException {
            out.beginText();
            out.setFont(font,size);
            out.newLineAtOffset(48,y);
            out.showText(text);
            out.endText();
            y-=size+8;
        }
        void heading(String text) throws IOException {
            space(65);
            y-=12;
            draw(text,bold,14);
        }
        void line(String text) throws IOException {
            StringBuilder row=new StringBuilder();
            float width=0;
            for (int cp:String.valueOf(text).codePoints().toArray()) {
                String glyph=Character.isISOControl(cp)?" ":Character.toString(cp);
                float w;
                try { w=regular.getStringWidth(glyph); }
                catch (IllegalArgumentException unsupported) {
                    glyph="[U+"+Integer.toHexString(cp).toUpperCase(java.util.Locale.ROOT)+"]";
                    w=regular.getStringWidth(glyph);
                }
                if (width+w>45000) {
                    space(20);
                    draw(row.toString(),regular,11);
                    row.setLength(0);
                    width=0;
                }
                row.append(glyph);
                width+=w;
            }
            space(20);
            draw(row.toString(),regular,11);
        }
        public void close() throws IOException { if (out!=null) out.close(); }
    }
}
