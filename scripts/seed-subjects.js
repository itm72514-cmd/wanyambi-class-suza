/**
 * Script ya Kupakia Masomo 20 ya Animal Health and Production (Wanyambi Class)
 * 
 * Matumizi:
 * node scripts/seed-subjects.js
 */

const admin = require("firebase-admin");
const path = require("path");
const fs = require("fs");

const serviceAccountPath = path.resolve(__dirname, "../serviceAccountKey.json");

if (!fs.existsSync(serviceAccountPath)) {
  console.error("❌ Hitilafu: 'serviceAccountKey.json' haikupatikana.");
  process.exit(1);
}

const serviceAccount = require(serviceAccountPath);

admin.initializeApp({
  credential: admin.credential.cert(serviceAccount)
});

const db = admin.firestore();

const SUBJECTS = [
  // --- YEAR 1 SEMESTER 1 ---
  {
    id: "AHP101",
    code: "AHP 101",
    name: "Gross Animal Anatomy",
    name_sw: "Anatomia ya Miili ya Wanyama",
    semester: "Y1S1",
    lecturer: "Dkt. Mlinga",
    credits: 4,
    description: "Uchunguzi wa kina wa mifupa, misuli, ogani na mifumo ya miili ya mifugo (ng'ombe, mbuzi, nguruwe na kuku)."
  },
  {
    id: "AHP102",
    code: "AHP 102",
    name: "Animal Physiology & Homeostasis",
    name_sw: "Fisiolojia ya Wanyama na Utendaji Kazi",
    semester: "Y1S1",
    lecturer: "Dkt. Mwambingu",
    credits: 4,
    description: "Utendaji kazi wa mifumo ya mmeng'enyo, damu, hewa, tezi na usawa wa kibaolojia mwilini mwa mifugo."
  },
  {
    id: "AHP103",
    code: "AHP 103",
    name: "General Animal Husbandry & Handling",
    name_sw: "Utunzaji Bora na Ushikaji wa Mifugo",
    semester: "Y1S1",
    lecturer: "Mwl. Chande",
    credits: 3,
    description: "Mbinu za kisasa za ujenzi wa mabanda, ushikaji salama wa wanyama wakubwa na wadogo, na ustawi wa mifugo."
  },
  {
    id: "AHP104",
    code: "AHP 104",
    name: "Biochemistry & Cellular Biology for Animal Health",
    name_sw: "Biolojia ya Seli na Kemia ya Viumbe",
    semester: "Y1S1",
    lecturer: "Dkt. Kessy",
    credits: 3,
    description: "Kemia ya seli za wanyama, amino asidi, protini, wanga, vitamini na vimeng'enya mwilini."
  },

  // --- YEAR 1 SEMESTER 2 ---
  {
    id: "AHP105",
    code: "AHP 105",
    name: "Veterinary Microbiology & Immunology",
    name_sw: "Mikrobiolojia na Kinga ya Wanyama",
    semester: "Y1S2",
    lecturer: "Prof. Lyimo",
    credits: 4,
    description: "Bakteria, virusi na kuvu wanaoshambulia mifugo, mifumo ya kinga ya mwili na utoaji wa chanjo."
  },
  {
    id: "AHP106",
    code: "AHP 106",
    name: "Veterinary Parasitology & Entomology",
    name_sw: "Vimelea na Wadudu wa Mifugo",
    semester: "Y1S2",
    lecturer: "Dkt. Hassan",
    credits: 4,
    description: "Minyoo (Helminths), kupe, mbung'o, viroboto na magonjwa ya protozoa (East Coast Fever, Nagana, n.k.)."
  },
  {
    id: "AHP107",
    code: "AHP 107",
    name: "Animal Nutrition & Pasture Management",
    name_sw: "Lishe ya Mifugo na Usimamizi wa Malisho",
    semester: "Y1S2",
    lecturer: "Eng. Baraka",
    credits: 4,
    description: "Uchambuzi wa viinilishe, kuchanganya vyakula vya mifugo kulingana na uzalishaji, na uhifadhi wa malisho."
  },
  {
    id: "AHP108",
    code: "AHP 108",
    name: "Forage Agronomy & Feed Processing",
    name_sw: "Kilimo cha Nyasi na Utengenezaji wa Chakula",
    semester: "Y1S2",
    lecturer: "Bi. Fatma",
    credits: 3,
    description: "Upandaji wa nyasi bora za malisho (Cenchrus, Brachiaria, n.k.), utengenezaji wa Silage na Hay."
  },

  // --- YEAR 2 SEMESTER 1 ---
  {
    id: "AHP201",
    code: "AHP 201",
    name: "General Veterinary Pathology & Necropsy",
    name_sw: "Magonjwa ya Mifugo na Upasuaji Maiti",
    semester: "Y2S1",
    lecturer: "Prof. Kimaro",
    credits: 4,
    description: "Mabadiliko ya kimaumbile ya viungo wakati wa magonjwa na utaratibu wa post-mortem kwa mifugo."
  },
  {
    id: "AHP202",
    code: "AHP 202",
    name: "Veterinary Pharmacology & Toxicology",
    name_sw: "Dawa za Mifugo na Sumu",
    semester: "Y2S1",
    lecturer: "Dkt. Mwangi",
    credits: 4,
    description: "Dawa za viua vijasumu (Antibiotics), minyoo, chanjo, vipimo vya dozi na sumu za mimea au kemikali."
  },
  {
    id: "AHP203",
    code: "AHP 203",
    name: "Dairy Cattle Production & Milk Hygiene",
    name_sw: "Ufugaji wa Ng'ombe wa Maziwa na Usafi",
    semester: "Y2S1",
    lecturer: "Bi. Joyce",
    credits: 3,
    description: "Usimamizi wa kundi la ng'ombe wa maziwa, ukamuaji bora, usafi wa maziwa na kuzuia ugonjwa wa kiwele (Mastitis)."
  },

  // --- YEAR 2 SEMESTER 2 ---
  {
    id: "AHP204",
    code: "AHP 204",
    name: "Beef Cattle, Sheep & Goat Production",
    name_sw: "Uzalishaji wa Ng'ombe wa Nyama, Mbuzi na Kondoo",
    semester: "Y2S2",
    lecturer: "Dkt. Juma",
    credits: 4,
    description: "Ufugaji wa mifugo ya nyama, ununuzi wa ndama, ulishaji wa kunenepesha (Feedlot) na masoko ya mifugo."
  },
  {
    id: "AHP205",
    code: "AHP 205",
    name: "Poultry & Swine Production",
    name_sw: "Ufugaji wa Kuku na Nguruwe",
    semester: "Y2S2",
    lecturer: "Mwl. Rashid",
    credits: 3,
    description: "Usimamizi wa kuku wa nyama na mayai (Broiler/Layer), ufugaji wa nguruwe, ulishaji na kinga ya magonjwa."
  },
  {
    id: "AHP206",
    code: "AHP 206",
    name: "Animal Breeding, Genetics & AI",
    name_sw: "Uzalishaji, Jenetiki na Upandikizaji Mimba",
    semester: "Y2S2",
    lecturer: "Dkt. Mlinga",
    credits: 3,
    description: "Misingi ya urithi wa tabia, uteuzi wa madume bora, na mbinu za kupandikiza mimba kwa chupa (Artificial Insemination)."
  },

  // --- YEAR 3 SEMESTER 1 ---
  {
    id: "AHP301",
    code: "AHP 301",
    name: "Infectious Diseases of Livestock & Zoonoses",
    name_sw: "Magonjwa ya Kuambukiza na Zoonoses",
    semester: "Y3S1",
    lecturer: "Dkt. Mwambingu",
    credits: 4,
    description: "Anthrax, Brucellosis, Rabies, FMD, CBPP na magonjwa yanayoambukiza kutoka kwa mifugo kwenda kwa binadamu."
  },
  {
    id: "AHP302",
    code: "AHP 302",
    name: "Veterinary Clinical Medicine & Surgery",
    name_sw: "Tiba na Upasuaji wa Mifugo",
    semester: "Y3S1",
    lecturer: "Prof. Lyimo",
    credits: 4,
    description: "Utambuzi wa magonjwa kliniki, kutoa ganzi (anesthesia), kushona majeraha, kutibu majipu na upasuaji mdogo."
  },
  {
    id: "AHP303",
    code: "AHP 303",
    name: "Theriogenology & Animal Reproduction",
    name_sw: "Uzazi na Magonjwa ya Uzazi wa Wanyama",
    semester: "Y3S1",
    lecturer: "Dkt. Kessy",
    credits: 3,
    description: "Mzunguko wa joto (Estrous cycle), ugumba, matatizo wakati wa kuzaa (Dystocia) na matunzo ya mtoto mchanga."
  },

  // --- YEAR 3 SEMESTER 2 ---
  {
    id: "AHP304",
    code: "AHP 304",
    name: "Meat Inspection & Veterinary Public Health",
    name_sw: "Ukaguzi wa Nyama na Afya ya Jamii",
    semester: "Y3S2",
    lecturer: "Dkt. Hassan",
    credits: 4,
    description: "Uchunguzi wa mifugo kabla na baada ya kuchinjwa (ante/post-mortem), magonjwa ya kuzuia nyama kuliwa na usafi wa machinjio."
  },
  {
    id: "AHP305",
    code: "AHP 305",
    name: "Veterinary Extension, Agribusiness & Farm Management",
    name_sw: "Ugani wa Mifugo na Biashara ya Kilimo",
    semester: "Y3S2",
    lecturer: "Bi. Fatma",
    credits: 3,
    description: "Mbinu za kuwaelimisha wafugaji, kutengeneza mpango wa biashara ya ufugaji, uwekaji wa kumbukumbu na faida."
  },
  {
    id: "AHP306",
    code: "AHP 306",
    name: "Field Practical Training & Clinical Attachment",
    name_sw: "Mafunzo ya Vitendo Nyanjani na Kliniki",
    semester: "Y3S2",
    lecturer: "Idara ya Mifugo",
    credits: 6,
    description: "Mafunzo ya miezi miwili kwenye mashamba ya serikali, machinjio, vituo vya chanjo na kliniki za mifugo."
  }
];

async function seedSubjects() {
  console.log("🌱 Inaanza kupakia masomo 20 ya Wanyambi Class kwenye Firestore...");
  const batch = db.batch();

  for (const subject of SUBJECTS) {
    const docRef = db.collection("subjects").doc(subject.id);
    batch.set(docRef, {
      code: subject.code,
      name: subject.name,
      name_sw: subject.name_sw,
      semester: subject.semester,
      lecturer: subject.lecturer,
      credits: subject.credits,
      description: subject.description,
      updated_at: Date.now()
    }, { merge: true });
  }

  await batch.commit();
  console.log(`✅ Masomo yote ${SUBJECTS.length} yamepakiwa kikamilifu kwenye mkusanyiko wa 'subjects'!`);
  process.exit(0);
}

seedSubjects().catch(err => {
  console.error("❌ Hitilafu ya kupakia masomo:", err);
  process.exit(1);
});
