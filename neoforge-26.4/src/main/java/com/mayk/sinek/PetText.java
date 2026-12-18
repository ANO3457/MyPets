package com.mayk.sinek;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

final class PetText {
    private PetText() {
    }

    // Server side: a pet without a custom name sends its translation key, so every client shows it in its own language.
    static String petName(net.minecraft.world.entity.Entity pet) {
        return pet.hasCustomName() ? pet.getCustomName().getString() : pet.getType().getDescriptionId();
    }

    static MutableComponent message(String key, Object... arguments) {
        return Component.translatable(key, arguments);
    }

    static String ui(String key, Object... arguments) {
        return message(key, arguments).getString();
    }

    // Pet AI and network fields keep their original values. Resolve known display labels on the client.
    static String label(String value) {
        MutableComponent text = component(value);
        return text == null ? value : text.getString();
    }

    // Server-safe variant: returns a translatable component that the receiving client resolves in its own language.
    static MutableComponent text(String value) {
        MutableComponent text = component(value);
        return text != null ? text : Component.literal(value == null ? "" : value);
    }

    private static final java.util.regex.Pattern WORK_MINUTES = java.util.regex.Pattern.compile("Çalışma süresi (\\d+) dk olarak ayarlandı");
    private static final java.util.regex.Pattern QUEUED_MINUTES = java.util.regex.Pattern.compile("(\\d+) dk ayarı pet yüklenince uygulanacak");
    private static final java.util.regex.Pattern QUEUED_REQUEST = java.util.regex.Pattern.compile("(.+) isteği alındı; pet yüklenince uygulanacak");
    private static final java.util.regex.Pattern COURIER_SOURCE = java.util.regex.Pattern.compile("Kaynak sandık (kaldırıldı|seçildi): (.+)");
    private static final java.util.regex.Pattern ROW_TAKEN = java.util.regex.Pattern.compile("Bir satır malzeme aldı: (\\d+) eşya");
    private static final java.util.regex.Pattern MINER_TRIP = java.util.regex.Pattern.compile("Kazı noktasına döndü; yeni (\\d+) dakika başladı");
    private static final java.util.regex.Pattern ENERGY_UPGRADE = java.util.regex.Pattern.compile("Enerji geliştirmesi (\\d+) açıldı");
    private static final java.util.regex.Pattern SHARED_WORK = java.util.regex.Pattern.compile("Ustalık: yakındaki (\\d+) işi birlikte tamamladı");
    private static final java.util.regex.Pattern OTHER_CROP = java.util.regex.Pattern.compile("Alanda (.+) var; ekin ayarı (.*)");
    private static final java.util.regex.Pattern KEEPER_ACTIVE = java.util.regex.Pattern.compile("Bölgeyi koruyor: (\\d+)/(\\d+) chunk aktif");
    private static final java.util.regex.Pattern APPROACHING = java.util.regex.Pattern.compile("(.+): yaklaşıyor");
    private static final java.util.regex.Pattern KEEPER_CHUNK = java.util.regex.Pattern.compile("Chunk (-?\\d+), (-?\\d+) (kaldırıldı|seçildi) \\((\\d+)/(\\d+)\\)");
    private static final java.util.regex.Pattern KEEPER_FULL = java.util.regex.Pattern.compile("Chunk hakkı dolu: (\\d+)/(\\d+); (.+)");
    private static final java.util.regex.Pattern KEEPER_UPGRADE = java.util.regex.Pattern.compile("(\\d+) (netherit külçesi|elmas) → (\\d+) chunk");
    private static final java.util.regex.Pattern MINER_EDGE = java.util.regex.Pattern.compile("Madenci alanının X ve Z kenarları en fazla (\\d+) blok olabilir; derinlik otomatik belirlenir\\.");
    private static final java.util.regex.Pattern MINER_RECALLED = java.util.regex.Pattern.compile("(.+) (-?\\d+, -?\\d+, -?\\d+) konumundaki sandığına geri çağrıldı");
    private static final String UNSUPPORTED_BLOCK = "Bu blok şemaya aktarılamıyor: ";

    // Returns null when the value is not a known display text.
    static MutableComponent component(String value) {
        if (value == null || value.isEmpty()) return null;
        if (value.startsWith("entity.pet.")) return message(value);
        String key = key(value);
        if (key != null) return message(key);
        java.util.regex.Matcher m;
        if ((m = WORK_MINUTES.matcher(value)).matches()) return message("feedback.pet.calisma_suresi_dk_ayarlandi", m.group(1));
        if ((m = QUEUED_MINUTES.matcher(value)).matches()) return message("feedback.pet.dk_ayari_pet_yuklenince_uygulanacak", m.group(1));
        if ((m = QUEUED_REQUEST.matcher(value)).matches()) return message("feedback.pet.istek_alindi_pet_yuklenince_uygulanacak", text(m.group(1)));
        if ((m = COURIER_SOURCE.matcher(value)).matches()) return message(m.group(1).equals("seçildi") ? "feedback.pet.kaynak_sandik_secildi_konum" : "feedback.pet.kaynak_sandik_kaldirildi_konum", m.group(2));
        if ((m = ROW_TAKEN.matcher(value)).matches()) return message("label.pet.bir_satir_malzeme_aldi_esya", m.group(1));
        if ((m = MINER_TRIP.matcher(value)).matches()) return message("label.pet.kazi_noktasina_dondu_yeni_dakika", m.group(1));
        if ((m = ENERGY_UPGRADE.matcher(value)).matches()) return message("label.pet.enerji_gelistirmesi_acildi_seviye", m.group(1));
        if ((m = SHARED_WORK.matcher(value)).matches()) return message("label.pet.ustalik_yakindaki_isi_birlikte_tamamladi", m.group(1));
        if ((m = OTHER_CROP.matcher(value)).matches()) return message("label.pet.alanda_var_ekin_ayari", m.group(1), m.group(2));
        if ((m = KEEPER_CHUNK.matcher(value)).matches()) return message(m.group(3).equals("seçildi") ? "feedback.pet.chunk_secildi_sayac" : "feedback.pet.chunk_kaldirildi_sayac", m.group(1), m.group(2), m.group(4), m.group(5));
        if ((m = KEEPER_FULL.matcher(value)).matches()) return message("feedback.pet.chunk_hakki_dolu_sayac", m.group(1), m.group(2), text(m.group(3)));
        if ((m = KEEPER_UPGRADE.matcher(value)).matches()) return message(m.group(2).equals("elmas") ? "label.pet.chunk_gelistirme_elmas" : "label.pet.chunk_gelistirme_netherit", m.group(1), m.group(3));
        if ((m = MINER_EDGE.matcher(value)).matches()) return message("feedback.pet.madenci_alani_kenar_siniri", m.group(1));
        if ((m = MINER_RECALLED.matcher(value)).matches()) return message("feedback.pet.madenci_sandigina_geri_cagrildi", text(m.group(1)), m.group(2));
        if (value.startsWith(UNSUPPORTED_BLOCK)) return message("feedback.pet.bu_blok_semaya_aktarilamiyor", value.substring(UNSUPPORTED_BLOCK.length()));
        if ((m = KEEPER_ACTIVE.matcher(value)).matches()) return message("label.pet.bolgeyi_koruyor_aktif", m.group(1), m.group(2));
        if ((m = APPROACHING.matcher(value)).matches()) return message("label.pet.durum_yaklasiyor", text(m.group(1)));
        String[][] prefixes = {
            {"Cevher topladı: ", "label.pet.cevher_topladi"},
            {"Odun topluyor: ", "label.pet.odun_topluyor"},
            {"Ekin ekildi: ", "label.pet.ekin_ekildi"},
            {"Malzeme bitti: ", "label.pet.malzeme_bitti"},
            {"Bölgeyi koruyor: ", "label.pet.bolgeyi_koruyor"},
            {"Destek / boşluk bekleyen yapı bloğu: ", "label.pet.destek_bosluk_bekleyen_yapi_blogu"},
            {"Bir satır malzeme aldı: ", "label.pet.bir_satir_malzeme_aldi"},
            {"Çantasındaki malzemeleri hızlı işliyor: ", "label.pet.cantasindaki_malzemeleri_hizli_isliyor"},
            {"Seçilen blok: ", "label.pet.secilen_blok"},
            {"İlk köşe: ", "label.pet.i_lk_kose"},
            {"Kaynak sandık ", "label.pet.kaynak_sandik"}
        };
        for (String[] pair : prefixes) {
            if (value.startsWith(pair[0])) return message(pair[1]).append(value.substring(pair[0].length()));
        }
        if (value.startsWith("Yapıda engel var: ") && value.endsWith("; mevcut blok korunuyor")) {
            String pos = value.substring("Yapıda engel var: ".length(), value.length() - "; mevcut blok korunuyor".length());
            return message("label.pet.yapida_engel_var_korunuyor", pos);
        }
        if (value.startsWith("Yapım alanı dolu: ") && value.endsWith("; sandığın üstünde temizlenmesini bekliyor")) {
            String pos = value.substring("Yapım alanı dolu: ".length(), value.length() - "; sandığın üstünde temizlenmesini bekliyor".length());
            return message("label.pet.yapim_alani_dolu").append(pos).append(message("label.pet.sandigin_ustunde_temizlenmesini_bekliyor"));
        }
        if (value.startsWith("Yemek sepetine ") && value.endsWith(" yiyecek bıraktı")) {
            String count = value.substring("Yemek sepetine ".length(), value.length() - " yiyecek bıraktı".length());
            return message("label.pet.yemek_sepetine_birakti", count);
        }
        if (value.startsWith("Alanda ") && value.endsWith(" olgun ekin var")) {
            String count = value.substring("Alanda ".length(), value.length() - " olgun ekin var".length());
            return message("label.pet.alanda_olgun_ekin_var", count);
        }
        if (value.endsWith(" (Çift)")) {
            return text(value.substring(0, value.length() - " (Çift)".length())).append(message("label.pet.cift"));
        }
        return null;
    }

    private static String key(String value) {
        return switch (value) {
            case " (derin maden katlarına genişletildi)" -> "label.pet.derin_maden_katlarina_genisletildi";
            case " (hesaplama sınırı)" -> "label.pet.hesaplama_siniri";
            case " (Çift)" -> "label.pet.cift";
            case " adlı peti (" -> "label.pet.adli_peti";
            case " atandı: " -> "label.pet.atandi";
            case " açıldı" -> "label.pet.acildi";
            case " chunk seçebilirsin" -> "label.pet.chunk_secebilirsin";
            case " dakika başladı" -> "label.pet.dakika_basladi";
            case " dk ayarı pet yüklenince uygulanacak" -> "label.pet.dk_ayari_pet_yuklenince_uygulanacak";
            case " dk olarak ayarlandı" -> "label.pet.dk_olarak_ayarlandi";
            case " etkin nöron=" -> "label.pet.etkin_noron";
            case " eşya" -> "label.pet.esya";
            case " isteği alındı; pet yüklenince uygulanacak" -> "label.pet.istegi_alindi_pet_yuklenince_uygulanacak";
            case " işi birlikte tamamladı" -> "label.pet.isi_birlikte_tamamladi";
            case " kaldırıldı" -> "label.pet.kaldirildi";
            case " kaçış=" -> "label.pet.kacis";
            case " netherit külçesi" -> "label.pet.netherit_kulcesi";
            case " petine bağlandı" -> "label.pet.petine_baglandi";
            case " sandığı" -> "label.pet.sandigi";
            case " sağ uçuş=" -> "label.pet.sag_ucus";
            case " seçildi" -> "label.pet.secildi";
            case " tarafından öldürüldü." -> "label.pet.tarafindan_olduruldu";
            case " var; ekin ayarı " -> "label.pet.var_ekin_ayari";
            case " yiyecek bıraktı" -> "label.pet.yiyecek_birakti";
            case " | olgun çalı hedefi=" -> "label.pet.olgun_cali_hedefi";
            case " İlk köşe korundu" -> "label.pet.i_lk_kose_korundu";
            case " şu an yüklü değil. İşlem bulunduğu bölge açılınca uygulanacak." -> "label.pet.su_an_yuklu_degil_i_slem_bulundugu";
            case "1–1440 arasında bir dakika yaz" -> "label.pet.1_1440_arasinda_bir_dakika_yaz";
            case "1–1440 arasında tam dakika gir" -> "label.pet.1_1440_arasinda_tam_dakika_gir";
            case ": Aç kaldı; yiyecek bekliyor" -> "label.pet.ac_kaldi_yiyecek_bekliyor";
            case ": Karnı doydu" -> "label.pet.karni_doydu";
            case ": Maden alanı derin katlara genişletildi; yeni alt sınır Y=" -> "label.pet.maden_alani_derin_katlara_genisletildi_yeni_alt";
            case ": Yemeği azaldı" -> "label.pet.yemegi_azaldi";
            case ": yaklaşıyor" -> "label.pet.yaklasiyor";
            case "; gerekli miktarı elinde tut" -> "label.pet.gerekli_miktari_elinde_tut";
            case "; sandığın üstünde temizlenmesini bekliyor" -> "label.pet.sandigin_ustunde_temizlenmesini_bekliyor";
            case "; örnek tüketilmedi. Malzemeleri petin sandığına koy" -> "label.pet.ornek_tuketilmedi_malzemeleri_petin_sandigina_koy";
            case "Alan aracı " -> "label.pet.alan_araci";
            case "Alan asasıyla sandık, inşaatçı asasıyla alan ata; bir blok seç" -> "label.pet.alan_asasiyla_sandik_insaatci_asasiyla_alan_ata";
            case "Alan asasıyla sandık; inşaatçı asasıyla iki köşe seç" -> "label.pet.alan_asasiyla_sandik_insaatci_asasiyla_iki_kose";
            case "Alan seçilmedi" -> "label.pet.alan_secilmedi";
            case "Alan seçimi sıfırlandı" -> "label.pet.alan_secimi_sifirlandi";
            case "Alan sıfırlandı; yeni alan seç" -> "label.pet.alan_sifirlandi_yeni_alan_sec";
            case "Ana depo dolu; yer açılmasını bekliyor" -> "label.pet.ana_depo_dolu_yer_acilmasini_bekliyor";
            case "Ana depo kendi kaynağı olamaz" -> "label.pet.ana_depo_kendi_kaynagi_olamaz";
            case "Ana depo seçilmedi" -> "label.pet.ana_depo_secilmedi";
            case "Ana depoya taşıyor" -> "label.pet.ana_depoya_tasiyor";
            case "Ana depoyu açıyor" -> "label.pet.ana_depoyu_aciyor";
            case "Arama katına geçiş açıyor" -> "label.pet.arama_katina_gecis_aciyor";
            case "Artan malzemeleri sandığa götürüyor" -> "label.pet.artan_malzemeleri_sandiga_goturuyor";
            case "Artan malzemeyi sandığa götürüyor" -> "label.pet.artan_malzemeyi_sandiga_goturuyor";
            case "Atanmadı" -> "label.pet.atanmadi";
            case "Aç:" -> "label.pet.ac";
            case "Aç: yiyecek bekliyor" -> "label.pet.ac_yiyecek_bekliyor";
            case "Açık kestirmeden sandığa dönüyor" -> "label.pet.acik_kestirmeden_sandiga_donuyor";
            case "Ağacın kalan dallarını buldu" -> "label.pet.agacin_kalan_dallarini_buldu";
            case "Ağaç bölgesi yüklü değil" -> "label.pet.agac_bolgesi_yuklu_degil";
            case "Ağaç kalmadı; eşyaları sandığa götürüyor" -> "label.pet.agac_kalmadi_esyalari_sandiga_goturuyor";
            case "Bakıcı" -> "label.pet.bakici";
            case "Bazı hücrelere ulaşılamıyor / blok yerleştirilemiyor; yeniden deneyecek" -> "label.pet.bazi_hucrelere_ulasilamiyor_blok_yerlestirilemiyor_yeniden_deneyecek";
            case "Bağlı pet bekleniyor" -> "label.pet.bagli_pet_bekleniyor";
            case "Bağlı pet bu dünyada bulunamadı" -> "label.pet.bagli_pet_bu_dunyada_bulunamadi";
            case "Bekçi asasıyla chunk seç" -> "label.pet.bekci_asasiyla_chunk_sec";
            case "Bir sandığa eğilerek sağ tıkla" -> "label.pet.bir_sandiga_egilerek_sag_tikla";
            case "Bir satır malzeme aldı: " -> "label.pet.bir_satir_malzeme_aldi";
            case "Bitkinin meyve toplama işlemi uygun değil; gövdesini koruyor" -> "label.pet.bitkinin_meyve_toplama_islemi_uygun_degil_govdesini";
            case "Blok seçildi; menüden inşaatı başlat" -> "label.pet.blok_secildi_menuden_insaati_baslat";
            case "Bu ağacın kalan dallarına yol bulamadı; sonra deneyecek" -> "label.pet.bu_agacin_kalan_dallarina_yol_bulamadi_sonra";
            case "Bu bloktan eşya alınamıyor; kilitli veya açılmamış sandık olabilir" -> "label.pet.bu_bloktan_esya_alinamiyor_kilitli_veya_acilmamis";
            case "Bu chunk bağlantı köprüsü; önce uçtaki chunk'ları kaldır" -> "label.pet.bu_chunk_baglanti_koprusu_once_uctaki_chunk";
            case "Bu ekine ulaşamadı; diğerlerini deniyor" -> "label.pet.bu_ekine_ulasamadi_digerlerini_deniyor";
            case "Bu eşya yerleştirilemez; bir blok seç" -> "label.pet.bu_esya_yerlestirilemez_bir_blok_sec";
            case "Bu hafıza yalnızca aynı tür pete takılabilir." -> "label.pet.bu_hafiza_yalnizca_ayni_tur_pete_takilabilir";
            case "Bu inşaatçı sana ait değil" -> "label.pet.bu_insaatci_sana_ait_degil";
            case "Bu madenci sana ait değil" -> "label.pet.bu_madenci_sana_ait_degil";
            case "Bu pet sana ait değil" -> "label.pet.bu_pet_sana_ait_degil";
            case "Bu pet çalışma alanı kullanmıyor" -> "label.pet.bu_pet_calisma_alani_kullanmiyor";
            case "Bu sandık kaynak olarak kullanılamaz" -> "label.pet.bu_sandik_kaynak_olarak_kullanilamaz";
            case "Bölge Bekçisi geliştirildi: " -> "label.pet.bolge_bekcisi_gelistirildi";
            case "Bölge Bekçisi için bekçi asasını kullan" -> "label.pet.bolge_bekcisi_icin_bekci_asasini_kullan";
            case "Bölge Bekçisi için bekçi asasını kullan; sandık veya iki köşe gerekmez" -> "label.pet.bolge_bekcisi_icin_bekci_asasini_kullan_sandik";
            case "Bölgeyi koruyor: " -> "label.pet.bolgeyi_koruyor";
            case "Cevher topladı: " -> "label.pet.cevher_topladi";
            case "Chunk hakkı dolu: " -> "label.pet.chunk_hakki_dolu";
            case "Chunk seçimi sıfırlandı; yeni chunk seç" -> "label.pet.chunk_secimi_sifirlandi_yeni_chunk_sec";
            case "Dala ulaşmak için yaprakları açıyor" -> "label.pet.dala_ulasmak_icin_yapraklari_aciyor";
            case "Dala yaklaşıyor" -> "label.pet.dala_yaklasiyor";
            case "Dar geçitteki engeli temizliyor" -> "label.pet.dar_gecitteki_engeli_temizliyor";
            case "Dar geçitten kurtuldu; görevine devam ediyor" -> "label.pet.dar_gecitten_kurtuldu_gorevine_devam_ediyor";
            case "Depodan yiyecek alıyor" -> "label.pet.depodan_yiyecek_aliyor";
            case "Destek / boşluk bekleyen yapı bloğu: " -> "label.pet.destek_bosluk_bekleyen_yapi_blogu";
            case "Dikenli/zehirli bitki için ustalık 1 gerekiyor" -> "label.pet.dikenli_zehirli_bitki_icin_ustalik_1_gerekiyor";
            case "Dikenli/zehirli yol için ustalık 1 gerekiyor" -> "label.pet.dikenli_zehirli_yol_icin_ustalik_1_gerekiyor";
            case "Dikimi açık fidanı kendi sandığından almaya gidiyor" -> "label.pet.dikimi_acik_fidani_kendi_sandigindan_almaya_gidiyor";
            case "Dönüş engelinin çevresinde güvenli tünel arıyor" -> "label.pet.donus_engelinin_cevresinde_guvenli_tunel_ariyor";
            case "Dönüş yolundaki engele yaklaşıyor" -> "label.pet.donus_yolundaki_engele_yaklasiyor";
            case "Dönüş yolundaki engeli açıyor" -> "label.pet.donus_yolundaki_engeli_aciyor";
            case "Dönüş yolundaki engeli kırıyor" -> "label.pet.donus_yolundaki_engeli_kiriyor";
            case "Ekine yaklaşıyor" -> "label.pet.ekine_yaklasiyor";
            case "Elindeki blokla pete tıkla; örnek tüketilmez" -> "label.pet.elindeki_blokla_pete_tikla_ornek_tuketilmez";
            case "Enerji geliştirmesi " -> "label.pet.enerji_gelistirmesi";
            case "Enerji peti aynı boyutta yüklü olmalı" -> "label.pet.enerji_peti_ayni_boyutta_yuklu_olmali";
            case "Enerji petinin istasyonunu P menüsünden ata" -> "label.pet.enerji_petinin_istasyonunu_p_menusunden_ata";
            case "Enerji üretiyor" -> "label.pet.enerji_uretiyor";
            case "Engeli dolaşan yeni dönüş yolunu kaydetti" -> "label.pet.engeli_dolasan_yeni_donus_yolunu_kaydetti";
            case "Engelli arama hattı için başka geçit arıyor" -> "label.pet.engelli_arama_hatti_icin_baska_gecit_ariyor";
            case "Eşyaları ana depoya götürüyor" -> "label.pet.esyalari_ana_depoya_goturuyor";
            case "Eşyaları sandığa koyuyor" -> "label.pet.esyalari_sandiga_koyuyor";
            case "Eşyaları sandığa taşıyor" -> "label.pet.esyalari_sandiga_tasiyor";
            case "Fidan stoğu: tür başına en fazla 64" -> "label.pet.fidan_stogu_tur_basina_en_fazla_64";
            case "Gördüğü cevhere gidiyor" -> "label.pet.gordugu_cevhere_gidiyor";
            case "Görev alanı seçildi: " -> "label.pet.gorev_alani_secildi";
            case "Görev için yalnız normal Minecraft sandığı atanabilir" -> "label.pet.gorev_icin_yalniz_normal_minecraft_sandigi_atanabilir";
            case "Görev sandığı" -> "label.pet.gorev_sandigi";
            case "Görev sıfırlandı" -> "label.pet.gorev_sifirlandi";
            case "Görev sıfırlandı; görev bağlantılarını tekrar ata" -> "label.pet.gorev_sifirlandi_gorev_baglantilarini_tekrar_ata";
            case "Gövdesine takılan dönüş engelini kırıyor" -> "label.pet.govdesine_takilan_donus_engelini_kiriyor";
            case "Güvensiz kazı adımını atladı" -> "label.pet.guvensiz_kazi_adimini_atladi";
            case "Hafıza aktarıldı." -> "label.pet.hafiza_aktarildi";
            case "Hasat beklerken ürünleri sandığa bırakacak" -> "label.pet.hasat_beklerken_urunleri_sandiga_birakacak";
            case "Hayvan ürünlerini sandığına bıraktı" -> "label.pet.hayvan_urunlerini_sandigina_birakti";
            case "Hayvan ürünlerini sandığına götürüyor" -> "label.pet.hayvan_urunlerini_sandigina_goturuyor";
            case "Hayvana zarar verilemedi; diğer işleri sürdürüyor" -> "label.pet.hayvana_zarar_verilemedi_diger_isleri_surduruyor";
            case "Hayvanların sıkıştırdığı yerden güvenli boşluğa çıktı" -> "label.pet.hayvanlarin_sikistirdigi_yerden_guvenli_bosluga_cikti";
            case "Hazır; menüden inşaatı başlat" -> "label.pet.hazir_menuden_insaati_baslat";
            case "Kapı, yatak ve çok parçalı bitkileri elle yerleştir; tek hücrelik bir blok seç" -> "label.pet.kapi_yatak_ve_cok_parcali_bitkileri_elle";
            case "Kargocunun alanı yok; eğilerek ana depo sandığını seç" -> "label.pet.kargocunun_alani_yok_egilerek_ana_depo_sandigini";
            case "Kaynak sandık " -> "label.pet.kaynak_sandik";
            case "Kaynak sandığından eşya alıyor" -> "label.pet.kaynak_sandigindan_esya_aliyor";
            case "Kayıtlı yola farklı açıdan yaklaşıyor" -> "label.pet.kayitli_yola_farkli_acidan_yaklasiyor";
            case "Kayıtlı yoldan kazıya dönüyor" -> "label.pet.kayitli_yoldan_kaziya_donuyor";
            case "Kayıtlı yoldan sandığa dönüyor" -> "label.pet.kayitli_yoldan_sandiga_donuyor";
            case "Kayıtlı yolun parçası yüklü değil" -> "label.pet.kayitli_yolun_parcasi_yuklu_degil";
            case "Kazı noktasına döndü; yeni " -> "label.pet.kazi_noktasina_dondu_yeni";
            case "Kazı noktasına dönüyor" -> "label.pet.kazi_noktasina_donuyor";
            case "Kazı yüzüne yaklaşıyor" -> "label.pet.kazi_yuzune_yaklasiyor";
            case "Kazıyor" -> "label.pet.kaziyor";
            case "Kemik tozu için sandığı açıyor" -> "label.pet.kemik_tozu_icin_sandigi_aciyor";
            case "Kemik tozu için yer açmalı" -> "label.pet.kemik_tozu_icin_yer_acmali";
            case "Kendi kargocunu aynı boyutta seç" -> "label.pet.kendi_kargocunu_ayni_boyutta_sec";
            case "Kendi sandığından dikim için bir fidan aldı" -> "label.pet.kendi_sandigindan_dikim_icin_bir_fidan_aldi";
            case "Kopyacı malzemesi" -> "label.pet.kopyaci_malzemesi";
            case "Kopyacı seçildi; alan asasıyla eğilerek malzeme sandığına tıkla. Yapı alanı takılan şemadan gelir" -> "label.pet.kopyaci_secildi_alan_asasiyla_egilerek_malzeme_sandigina";
            case "Kopyacıya alan asasıyla malzeme sandığı ata" -> "label.pet.kopyaciya_alan_asasiyla_malzeme_sandigi_ata";
            case "Kopyayı yerleştirmek için güvenli konuma gidiyor" -> "label.pet.kopyayi_yerlestirmek_icin_guvenli_konuma_gidiyor";
            case "Kırılmaz taban: birkaç blok yukarıdaki katı araştıracak" -> "label.pet.kirilmaz_taban_birkac_blok_yukaridaki_kati_arastiracak";
            case "Kırılmaz tabanın üstünde güvenli arama katı buluyor" -> "label.pet.kirilmaz_tabanin_ustunde_guvenli_arama_kati_buluyor";
            case "Lava girmeden güvenli kırma konumuna gidiyor" -> "label.pet.lava_girmeden_guvenli_kirma_konumuna_gidiyor";
            case "Maden alanına gidiyor" -> "label.pet.maden_alanina_gidiyor";
            case "Madenci alanının X ve Z kenarları en fazla " -> "label.pet.madenci_alaninin_x_ve_z_kenarlari_en";
            case "Madenci aynı boyutta yüklü olmalı" -> "label.pet.madenci_ayni_boyutta_yuklu_olmali";
            case "Madenci için bekleyen bir işlem var" -> "label.pet.madenci_icin_bekleyen_bir_islem_var";
            case "Madenci kesede; önce keseden çıkar" -> "label.pet.madenci_kesede_once_keseden_cikar";
            case "Madenci sandığı dolu" -> "label.pet.madenci_sandigi_dolu";
            case "Madenci sandığı dolu; yer açılmasını bekliyor" -> "label.pet.madenci_sandigi_dolu_yer_acilmasini_bekliyor";
            case "Madenci yüklü değil; bölgesi yüklenince sandığına çağrılacak" -> "label.pet.madenci_yuklu_degil_bolgesi_yuklenince_sandigina_cagrilacak";
            case "MaleCNS | sol uçuş=" -> "label.pet.malecns_sol_ucus";
            case "Malzeme sandığı dolu; artan malzeme üzerinde tutuluyor" -> "label.pet.malzeme_sandigi_dolu_artan_malzeme_uzerinde_tutuluyor";
            case "Malzeme sandığı yüklü değil" -> "label.pet.malzeme_sandigi_yuklu_degil";
            case "Malzeme sandığını açıyor" -> "label.pet.malzeme_sandigini_aciyor";
            case "Malzeme taşımak için sandıkta / envanterde yer bekliyor" -> "label.pet.malzeme_tasimak_icin_sandikta_envanterde_yer_bekliyor";
            case "Malzeme ve çıktı sandığı farklı olmalı" -> "label.pet.malzeme_ve_cikti_sandigi_farkli_olmali";
            case "Mağara" -> "label.pet.magara";
            case "Mağarada yeni yolu geziyor" -> "label.pet.magarada_yeni_yolu_geziyor";
            case "Meyveleri topladı; dal ve sarmaşık yerinde kaldı" -> "label.pet.meyveleri_topladi_dal_ve_sarmasik_yerinde_kaldi";
            case "Meyveyi topladı; sap yerinde kaldı" -> "label.pet.meyveyi_topladi_sap_yerinde_kaldi";
            case "Normal madenci: alanını tekrar seç" -> "label.pet.normal_madenci_alanini_tekrar_sec";
            case "P menüsünden istasyon ata" -> "label.pet.p_menusunden_istasyon_ata";
            case "Pet için bekleyen başka bir işlem var" -> "label.pet.pet_icin_bekleyen_baska_bir_islem_var";
            case "Pet kesede; önce keseden çıkar" -> "label.pet.pet_kesede_once_keseden_cikar";
            case "Pet yemek arıyor" -> "label.pet.pet_yemek_ariyor";
            case "Pirinç başağını topladı; sudaki kök yeniden büyüyecek" -> "label.pet.pirinc_basagini_topladi_sudaki_kok_yeniden_buyuyecek";
            case "Pişirme" -> "label.pet.pisirme";
            case "Sahibini takip ediyor; inşaat duraklatıldı" -> "label.pet.sahibini_takip_ediyor_insaat_duraklatildi";
            case "Sahibinin yanında; inşaat duraklatıldı" -> "label.pet.sahibinin_yaninda_insaat_duraklatildi";
            case "Sandık atanamadı; başka mesleğe veya oyuncuya ait olabilir" -> "label.pet.sandik_atanamadi_baska_meslege_veya_oyuncuya_ait";
            case "Sandık belirlendi" -> "label.pet.sandik_belirlendi";
            case "Sandık dolu" -> "label.pet.sandik_dolu";
            case "Sandık dolu; artan malzeme üzerinde" -> "label.pet.sandik_dolu_artan_malzeme_uzerinde";
            case "Sandık dolu; yer açılmasını bekliyor" -> "label.pet.sandik_dolu_yer_acilmasini_bekliyor";
            case "Sandık için alan asasıyla eğilerek tıkla; iki köşeyi inşaatçı asasıyla seç" -> "label.pet.sandik_icin_alan_asasiyla_egilerek_tikla_iki";
            case "Sandık için alan asasıyla eğilerek tıkla; yapı alanı şemadan gelir" -> "label.pet.sandik_icin_alan_asasiyla_egilerek_tikla_yapi";
            case "Sandık kargocunun merkezinden uzakta; sınır her yönde 256 blok" -> "label.pet.sandik_kargocunun_merkezinden_uzakta_sinir_her_yonde";
            case "Sandık seçilmedi" -> "label.pet.sandik_secilmedi";
            case "Sandık seçilmedi; tekrar ata" -> "label.pet.sandik_secilmedi_tekrar_ata";
            case "Sandık yüklü değil" -> "label.pet.sandik_yuklu_degil";
            case "Sandıkta kemik tozu kalmadı" -> "label.pet.sandikta_kemik_tozu_kalmadi";
            case "Sandıktaki kemik tozunu kullandı" -> "label.pet.sandiktaki_kemik_tozunu_kullandi";
            case "Sandıktan kemik tozu aldı" -> "label.pet.sandiktan_kemik_tozu_aldi";
            case "Sandıktan kemik tozu almaya gidiyor" -> "label.pet.sandiktan_kemik_tozu_almaya_gidiyor";
            case "Sandığa dönüyor" -> "label.pet.sandiga_donuyor";
            case "Sandığa çağrıldı; eşyalarını boşaltıyor" -> "label.pet.sandiga_cagrildi_esyalarini_bosaltiyor";
            case "Sandığı açıyor" -> "label.pet.sandigi_aciyor";
            case "Sandığın ustalık kademesi bu petten yüksek" -> "label.pet.sandigin_ustalik_kademesi_bu_petten_yuksek";
            case "Sandığın ustalık kademesi petten yüksek; daha usta pet gerekiyor" -> "label.pet.sandigin_ustalik_kademesi_petten_yuksek_daha_usta";
            case "Sandığın üstü kapalı; güvenli bekleme yeri aç" -> "label.pet.sandigin_ustu_kapali_guvenli_bekleme_yeri_ac";
            case "Sandığın üzerinde yeni ağaç bekliyor" -> "label.pet.sandigin_uzerinde_yeni_agac_bekliyor";
            case "Sandığına yeni dönüş tüneli açıyor" -> "label.pet.sandigina_yeni_donus_tuneli_aciyor";
            case "Sandığına yeni dönüş yolu arıyor" -> "label.pet.sandigina_yeni_donus_yolu_ariyor";
            case "Seçilen alanda güvenli giriş yok" -> "label.pet.secilen_alanda_guvenli_giris_yok";
            case "Seçilen blok: " -> "label.pet.secilen_blok";
            case "Seçilen chunk yükleniyor" -> "label.pet.secilen_chunk_yukleniyor";
            case "Seçilen chunk'lar en fazla 3×3 bölgeye sığmalı" -> "label.pet.secilen_chunk_lar_en_fazla_3_3";
            case "Seçilen kaynak sandığına gidiyor" -> "label.pet.secilen_kaynak_sandigina_gidiyor";
            case "Seçili bölgedeki arama hatlarını tamamladı" -> "label.pet.secili_bolgedeki_arama_hatlarini_tamamladi";
            case "Seçili katı yatay hatlarla araştırıyor" -> "label.pet.secili_kati_yatay_hatlarla_arastiriyor";
            case "Seçili sandıklarda taşınacak eşya bekliyor" -> "label.pet.secili_sandiklarda_tasinacak_esya_bekliyor";
            case "Seçilmedi" -> "label.pet.secilmedi";
            case "Bekliyor" -> "label.pet.bekliyor";
            case "Dar dönüş geçidini dolaşan rota arıyor" -> "label.pet.dar_donus_gecidini_dolasan_rota_ariyor";
            case "Simya malzeme sandığı atanamadı; sandık başka mesleğe ait olabilir" -> "label.pet.simya_malzeme_sandigi_atanamadi_sandik_baska_meslege";
            case "Simya malzeme sandığı atandı: " -> "label.pet.simya_malzeme_sandigi_atandi";
            case "Simya malzeme sandığı belirlendi" -> "label.pet.simya_malzeme_sandigi_belirlendi";
            case "Simya malzeme sandığı seçilmedi" -> "label.pet.simya_malzeme_sandigi_secilmedi";
            case "Simya malzeme sandığını tekrar ata" -> "label.pet.simya_malzeme_sandigini_tekrar_ata";
            case "Simya çıktısı" -> "label.pet.simya_ciktisi";
            case "Simyacıya alan gerekmez; eğilerek malzeme ve XP çıktı sandıklarını seç" -> "label.pet.simyaciya_alan_gerekmez_egilerek_malzeme_ve_xp";
            case "Son kazı noktasına dönüyor" -> "label.pet.son_kazi_noktasina_donuyor";
            case "Son çıkışı kapatmadan önce dışarı çıkacak" -> "label.pet.son_cikisi_kapatmadan_once_disari_cikacak";
            case "Son çıkışı kapatmadan önce sandık tarafına çıkıyor" -> "label.pet.son_cikisi_kapatmadan_once_sandik_tarafina_cikiyor";
            case "Sıfırlama pet yüklenince uygulanacak" -> "label.pet.sifirlama_pet_yuklenince_uygulanacak";
            case "Sıkıştığı dar geçitten kurtuluyor" -> "label.pet.sikistigi_dar_gecitten_kurtuluyor";
            case "Sıradaki arama hattının bölgesi yüklü değil" -> "label.pet.siradaki_arama_hattinin_bolgesi_yuklu_degil";
            case "Tabandan yükselip yatay aramaya geçiyor" -> "label.pet.tabandan_yukselip_yatay_aramaya_geciyor";
            case "Takip kapalı; inşaat için Devam et" -> "label.pet.takip_kapali_insaat_icin_devam_et";
            case "Taş jeneratörü" -> "label.pet.tas_jeneratoru";
            case "Taş jeneratörü alanının her kenarı en fazla 16 blok olabilir." -> "label.pet.tas_jeneratoru_alaninin_her_kenari_en_fazla";
            case "Taş jeneratörü sandığı dolu; yer açılmasını bekliyor" -> "label.pet.tas_jeneratoru_sandigi_dolu_yer_acilmasini_bekliyor";
            case "Taş jeneratöründen topluyor" -> "label.pet.tas_jeneratorunden_topluyor";
            case "Taş modu: alan asasıyla makine alanını ve sandığını seç" -> "label.pet.tas_modu_alan_asasiyla_makine_alanini_ve";
            case "Taş modu: alan asasıyla su–lav düzeneğinin iki köşesini seç" -> "label.pet.tas_modu_alan_asasiyla_su_lav_duzeneginin";
            case "Taşa yakın, kuru ve açık bir kırma noktası bekliyor" -> "label.pet.tasa_yakin_kuru_ve_acik_bir_kirma";
            case "Taşın yeniden oluşmasını bekliyor" -> "label.pet.tasin_yeniden_olusmasini_bekliyor";
            case "Taşınacak eşya yok" -> "label.pet.tasinacak_esya_yok";
            case "Teslimat tamamlandı" -> "label.pet.teslimat_tamamlandi";
            case "Toplu çiftleştirme: diğer hayvana yem götürüyor" -> "label.pet.toplu_ciftlestirme_diger_hayvana_yem_goturuyor";
            case "Toplu çiftleştirme: ilk hayvana yem götürüyor" -> "label.pet.toplu_ciftlestirme_ilk_hayvana_yem_goturuyor";
            case "Toplu çiftleştirme: yeni yavru doğdu" -> "label.pet.toplu_ciftlestirme_yeni_yavru_dogdu";
            case "Ustalık: alandaki yumurtaları topluyor" -> "label.pet.ustalik_alandaki_yumurtalari_topluyor";
            case "Ustalık: fidanı dikmeye gidiyor" -> "label.pet.ustalik_fidani_dikmeye_gidiyor";
            case "Ustalık: fidanı en az 5 blok aralıkla dikti" -> "label.pet.ustalik_fidani_en_az_5_blok_aralikla";
            case "Ustalık: hayvan ürünlerini topladı" -> "label.pet.ustalik_hayvan_urunlerini_topladi";
            case "Ustalık: pişmiş eti ve ürünleri topladı" -> "label.pet.ustalik_pismis_eti_ve_urunleri_topladi";
            case "Ustalık: sınırı aşan hayvana yaklaşıyor" -> "label.pet.ustalik_siniri_asan_hayvana_yaklasiyor";
            case "Ustalık: yakındaki " -> "label.pet.ustalik_yakindaki";
            case "Ustalık: yaprakları topladı" -> "label.pet.ustalik_yapraklari_topladi";
            case "Ustalık: yaprağa yaklaşıyor" -> "label.pet.ustalik_yapraga_yaklasiyor";
            case "Ustalık: yerdeki fidanı aldı" -> "label.pet.ustalik_yerdeki_fidani_aldi";
            case "Ustalık: yerdeki fidanı almaya gidiyor" -> "label.pet.ustalik_yerdeki_fidani_almaya_gidiyor";
            case "Ustalık: yere düşen meyveyi topladı" -> "label.pet.ustalik_yere_dusen_meyveyi_topladi";
            case "Uygun hayvan çifti veya yiyecek bekliyor" -> "label.pet.uygun_hayvan_cifti_veya_yiyecek_bekliyor";
            case "Uzak dalı erteleyip diğer oduna gidiyor" -> "label.pet.uzak_dali_erteleyip_diger_oduna_gidiyor";
            case "XP çıktı sandığı dolu" -> "label.pet.xp_cikti_sandigi_dolu";
            case "XP çıktı sandığı dolu; yer açılmasını bekliyor" -> "label.pet.xp_cikti_sandigi_dolu_yer_acilmasini_bekliyor";
            case "XP şişelerini topluca bıraktı" -> "label.pet.xp_siselerini_topluca_birakti";
            case "XP şişelerini topluca taşıyor" -> "label.pet.xp_siselerini_topluca_tasiyor";
            case "XP şişesini çantasında üretti" -> "label.pet.xp_sisesini_cantasinda_uretti";
            case "Yakıt bekliyor" -> "label.pet.yakit_bekliyor";
            case "Yakıt veya boş kap çıkışını kontrol et" -> "label.pet.yakit_veya_bos_kap_cikisini_kontrol_et";
            case "Yapı şeması" -> "label.pet.yapi_semasi";
            case "Yapıda engel var: " -> "label.pet.yapida_engel_var";
            case "Yapım alanı dolu: " -> "label.pet.yapim_alani_dolu";
            case "Yapım alanının tamamını kontrol ediyor" -> "label.pet.yapim_alaninin_tamamini_kontrol_ediyor";
            case "Yapım alanının yüklenmesini sandıkta bekliyor" -> "label.pet.yapim_alaninin_yuklenmesini_sandikta_bekliyor";
            case "Yapım sonrası dönüş yolunu kontrol ediyor" -> "label.pet.yapim_sonrasi_donus_yolunu_kontrol_ediyor";
            case "Yem sandığını açıyor" -> "label.pet.yem_sandigini_aciyor";
            case "Yem taşımak için yer yok" -> "label.pet.yem_tasimak_icin_yer_yok";
            case "Yemek almak için ana depoya gidiyor" -> "label.pet.yemek_almak_icin_ana_depoya_gidiyor";
            case "Yemek bekliyor; kazı noktası korunuyor" -> "label.pet.yemek_bekliyor_kazi_noktasi_korunuyor";
            case "Yemek dönüşü: sandık yüklü değil" -> "label.pet.yemek_donusu_sandik_yuklu_degil";
            case "Yemek sepetine yiyecek taşıyor" -> "label.pet.yemek_sepetine_yiyecek_tasiyor";
            case "Yemeği sepete bırakıyor" -> "label.pet.yemegi_sepete_birakiyor";
            case "Yeni chunk seçilenlere kenardan temas etmeli; boşluk veya çapraz bağlantı olmaz" -> "label.pet.yeni_chunk_secilenlere_kenardan_temas_etmeli_bosluk";
            case "Yeni dönüş tüneli için güvenli geçiş arıyor" -> "label.pet.yeni_donus_tuneli_icin_guvenli_gecis_ariyor";
            case "Yeni engel çıktı; dönüş rotasını yeniliyor" -> "label.pet.yeni_engel_cikti_donus_rotasini_yeniliyor";
            case "Yeni iş için hazır" -> "label.pet.yeni_is_icin_hazir";
            case "Yeni konum: alanı ve sandığı tekrar ata" -> "label.pet.yeni_konum_alani_ve_sandigi_tekrar_ata";
            case "Yeni rotadan sandığına dönüyor" -> "label.pet.yeni_rotadan_sandigina_donuyor";
            case "Yerdeki fidanı stoklamak için almaya gidiyor" -> "label.pet.yerdeki_fidani_stoklamak_icin_almaya_gidiyor";
            case "Yerleştirilecek blokla pete sağ tıkla" -> "label.pet.yerlestirilecek_blokla_pete_sag_tikla";
            case "Yerleştirme sonrası sandık / yemek yolunu kontrol ediyor" -> "label.pet.yerlestirme_sonrasi_sandik_yemek_yolunu_kontrol_ediyor";
            case "Yol hafızası sıfırlandı" -> "label.pet.yol_hafizasi_sifirlandi";
            case "kaldırıldı: " -> "label.pet.kaldirildi_dba999f9";
            case "seçildi: " -> "label.pet.secildi_8f3eff69";
            case "taşıyor" -> "label.pet.tasiyor";
            case "Çalışma duraklatıldı" -> "label.pet.calisma_duraklatildi";
            case "Çalışma durduruldu" -> "label.pet.calisma_durduruldu";
            case "Çalışma süresi " -> "label.pet.calisma_suresi";
            case "Çalışma turu bitti; sandığa dönüyor" -> "label.pet.calisma_turu_bitti_sandiga_donuyor";
            case "Çalışmaya devam ediyor" -> "label.pet.calismaya_devam_ediyor";
            case "Çantasındaki malzemeleri hızlı işliyor: " -> "label.pet.cantasindaki_malzemeleri_hizli_isliyor";
            case "Çift sandığın diğer yarısı kargocunun merkezinden uzakta" -> "label.pet.cift_sandigin_diger_yarisi_kargocunun_merkezinden_uzakta";
            case "Çiftçi" -> "label.pet.ciftci";
            case "Çıktı sandığını açıyor" -> "label.pet.cikti_sandigini_aciyor";
            case "Önce kargocunun ana deposunu ata" -> "label.pet.once_kargocunun_ana_deposunu_ata";
            case "Önce madencine 5 normal altın elma yedir" -> "label.pet.once_madencine_5_normal_altin_elma_yedir";
            case "Üretilen taşları sandığa taşıyor" -> "label.pet.uretilen_taslari_sandiga_tasiyor";
            case "Üretilen şişeler için yer bekliyor" -> "label.pet.uretilen_siseler_icin_yer_bekliyor";
            case "Ürün sandığı dolu; yer açılmasını bekliyor" -> "label.pet.urun_sandigi_dolu_yer_acilmasini_bekliyor";
            case "Ürün sandığını açıyor" -> "label.pet.urun_sandigini_aciyor";
            case "öldü." -> "label.pet.oldu";
            case "İlk köşe: " -> "label.pet.i_lk_kose";
            case "İnek" -> "label.pet.i_nek";
            case "İnşa ediyor" -> "label.pet.i_nsa_ediyor";
            case "İnşaat için güvenli uçuş konumuna gidiyor" -> "label.pet.i_nsaat_icin_guvenli_ucus_konumuna_gidiyor";
            case "İnşaat tamam; kendi sandığının üstünde bekliyor" -> "label.pet.i_nsaat_tamam_kendi_sandiginin_ustunde_bekliyor";
            case "İnşaat tamamlandı; kendi sandığının üstüne dönüyor" -> "label.pet.i_nsaat_tamamlandi_kendi_sandiginin_ustune_donuyor";
            case "İnşaatçı için bekleyen bir işlem var" -> "label.pet.i_nsaatci_icin_bekleyen_bir_islem_var";
            case "İnşaatçı kesede; önce keseden çıkar" -> "label.pet.i_nsaatci_kesede_once_keseden_cikar";
            case "İnşaatçı malzemesi" -> "label.pet.i_nsaatci_malzemesi";
            case "İnşaatçı peti aynı boyutta yüklü olmalı" -> "label.pet.i_nsaatci_peti_ayni_boyutta_yuklu_olmali";
            case "İnşaatçı seçildi; alan asasıyla eğilerek malzeme sandığına tıkla. İki köşe için inşaatçı asasını kullan" -> "label.pet.i_nsaatci_secildi_alan_asasiyla_egilerek_malzeme";
            case "İnşaatçının bölgesi yükleniyor; ardından yanına gelecek" -> "label.pet.i_nsaatcinin_bolgesi_yukleniyor_ardindan_yanina_gelecek";
            case "İnşaatçıya özel asayı doğru pete bağla" -> "label.pet.i_nsaatciya_ozel_asayi_dogru_pete_bagla";
            case "İnşaatçıyla aynı boyutta olmalısın" -> "label.pet.i_nsaatciyla_ayni_boyutta_olmalisin";
            case "İstasyon ataması kaldırıldı" -> "label.pet.i_stasyon_atamasi_kaldirildi";
            case "İstasyon bölgesine gidiyor" -> "label.pet.i_stasyon_bolgesine_gidiyor";
            case "İstasyon kaldırılmış; yeniden ata" -> "label.pet.i_stasyon_kaldirilmis_yeniden_ata";
            case "İstasyona gidiyor" -> "label.pet.i_stasyona_gidiyor";
            case "Şema malzemesi almaya gidiyor" -> "label.pet.sema_malzemesi_almaya_gidiyor";
            case "Şema onaylandı; malzemelerle inşa ediyor" -> "label.pet.sema_onaylandi_malzemelerle_insa_ediyor";
            case "Şema tak; gölgeyi konumlandırıp onayla" -> "label.pet.sema_tak_golgeyi_konumlandirip_onayla";
            case "Şema takılmadı" -> "label.pet.sema_takilmadi";
            case "Şema çoğalt" -> "label.pet.sema_cogalt";
            case "Şema çoğaltmak için pete yaklaş" -> "label.pet.sema_cogaltmak_icin_pete_yaklas";
            case "Şemayı inşa ediyor" -> "label.pet.semayi_insa_ediyor";
            case "Yok" -> "ui.pet.none";
            case "Koyun" -> "ui.pet.koyun";
            case "Domuz" -> "ui.pet.domuz";
            case "Tavuk" -> "ui.pet.tavuk";
            case "Kesim" -> "label.pet.kesim";
            case "Ganimet" -> "label.pet.ganimet";
            case "Yumurta toplama" -> "label.pet.yumurta_toplama";
            case "Malzeme almaya gidiyor" -> "label.pet.malzeme_almaya_gidiyor";
            case "Malzeme bekliyor" -> "label.pet.malzeme_bekliyor";
            case "Ana depo dolu" -> "label.pet.ana_depo_dolu";
            case "Yemek sepetine gidiyor" -> "label.pet.yemek_sepetine_gidiyor";
            case "Olgun ekin hasat edilip yeniden ekildi" -> "label.pet.olgun_ekin_hasat_edilip_yeniden_ekildi";
            case "Olgun ekin hasat edildi; tohum bekliyor" -> "label.pet.olgun_ekin_hasat_edildi_tohum_bekliyor";
            case "Ekinleri izliyor" -> "label.pet.ekinleri_izliyor";
            case "Bu inşaatçı sana ait değil veya artık hayatta değil" -> "label.pet.bu_insaatci_sana_ait_degil_veya_artik_hayatta_degil";
            case "İnşaatçıyı çağırmak için aynı boyutta olmalısın" -> "label.pet.insaatciyi_cagirmak_icin_ayni_boyutta_olmalisin";
            case "Yanında inşaatçının sığacağı güvenli boşluk bulunamadı" -> "label.pet.yaninda_insaatcinin_sigacagi_guvenli_bosluk_bulunamadi";
            case "İnşaatçı yanına geldi; görev ve malzemeler korundu. Devam et ile işine döner" -> "label.pet.insaatci_yanina_geldi_gorev_ve_malzemeler_korundu";
            case "Şema en fazla 32 blok kenarlı ve 8.192 hücrelik olabilir" -> "feedback.pet.sema_en_fazla_32_kenar_8192_hucre";
            case "Şema en fazla 128 tablo / çerçeve içerebilir" -> "feedback.pet.sema_en_fazla_128_tablo_cerceve";
            case "Geçersiz şema koordinatı" -> "feedback.pet.gecersiz_sema_koordinati";
            case "Kapının / uzun bitkinin iki yarısını da seç" -> "feedback.pet.kapinin_uzun_bitkinin_iki_yarisini_sec";
            case "Yatağın iki yarısını da seç" -> "feedback.pet.yatagin_iki_yarisini_sec";
            case "Çakışan çok parçalı blok" -> "feedback.pet.cakisan_cok_parcali_blok";
            case "Tablo / çerçeve seçili alanın dışında" -> "feedback.pet.tablo_cerceve_secili_alanin_disinda";
            case "Şema sınırı: kenar 32, toplam 8.192 hücre" -> "feedback.pet.sema_siniri_kenar_32_toplam_8192";
            case "Kaynak alan yüklü ve dünya sınırları içinde olmalı" -> "feedback.pet.kaynak_alan_yuklu_ve_dunya_sinirlarinda_olmali";
            case "Seçili alanda yapı yok" -> "feedback.pet.secili_alanda_yapi_yok";
            case "Şemada en fazla 512 farklı blok durumu olabilir" -> "feedback.pet.semada_en_fazla_512_blok_durumu";
            case "Şema boş veya sürümü tanınmıyor" -> "feedback.pet.sema_bos_veya_surumu_taninmiyor";
            case "Geçersiz şema boyutu" -> "feedback.pet.gecersiz_sema_boyutu";
            case "Geçersiz şema paleti" -> "feedback.pet.gecersiz_sema_paleti";
            case "Desteklenmeyen asılı eşya" -> "feedback.pet.desteklenmeyen_asili_esya";
            case "Tablo türü tanınmıyor" -> "feedback.pet.tablo_turu_taninmiyor";
            case "Çerçevedeki özel / hasarlı eşya önce çıkarılmalı; içerik veya büyü kopyalanmaz" -> "feedback.pet.cercevedeki_ozel_esya_once_cikarilmali";
            case "Çerçeve eşyası tanınmıyor" -> "feedback.pet.cerceve_esyasi_taninmiyor";
            case "Bu madenci sana ait değil veya artık hayatta değil" -> "feedback.pet.bu_madenci_sana_ait_degil_veya_hayatta_degil";
            case "Madencinin bağlı sandığı bulunamadı veya yüklü değil" -> "feedback.pet.madencinin_bagli_sandigi_bulunamadi";
            case "Sandığın çevresinde madencinin sığacağı güvenli boşluk yok" -> "feedback.pet.sandigin_cevresinde_madenciye_bosluk_yok";
            case "Kenar en fazla 128, alan hacmi en fazla 32.768 blok olabilir." -> "feedback.pet.kenar_en_fazla_128_hacim_32768";
            case "Pet kesesi dolu: 4/4" -> "feedback.pet.pet_kesesi_dolu";
            case "Hayvan yemini almaya gidiyor" -> "label.pet.hayvan_yemini_almaya_gidiyor";
            case "Simya malzemesine gidiyor" -> "label.pet.simya_malzemesine_gidiyor";
            case "Pet istasyona geliyor" -> "label.pet.pet_istasyona_geliyor";
            case "Enerji deposu dolu" -> "label.pet.enerji_deposu_dolu";
            case "Alan belirlendi" -> "label.pet.alan_belirlendi";
            case "Son kademe: 9 chunk (3×3)" -> "label.pet.son_kademe_9_chunk";
            case "Oduncu" -> "label.pet.oduncu";
            case "Madenci" -> "label.pet.madenci";
            case "Simya malzemesi" -> "label.pet.simya_malzemesi";
            case "Ana depo" -> "feedback.pet.ana_depo";
            case "Yemek sepeti" -> "label.pet.yemek_sepeti";
            default -> null;
        };
    }
}
