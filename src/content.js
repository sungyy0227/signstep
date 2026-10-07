// Design content: photographed expressions, with provisional English explanations.
// A release still requires an independent content review, as specified in the PRD.
window.SignContent = {
  categories: [
    {id:'transport',name:'Transport',hint:'Find your way, one sign at a time.',icon:'train',photo:'street'},
    {id:'food',name:'Food & cafés',hint:'From your first coffee to a local meal.',icon:'cup',photo:'cafe'},
    {id:'shops',name:'Shops & daily life',hint:'Feel a little more at home.',icon:'shop',photo:'pharmacy'}
  ],
  cards: [
    ['t01','transport','street','북촌로','Bukchon Road','A street name. 로 at the end of a name means road. Look at the sign on the left.'],
    ['t02','transport','street','삼일대로','Samil Avenue','A street name on the right. 대로 is used for a large road or avenue.'],
    ['t03','transport','bicycle','자전거','Bicycle','The first part of the blue sign tells you this place is for bicycles.'],
    ['t04','transport','bicycle','보관소','Storage area','A place where something can be kept. Here it follows 자전거.'],
    ['t05','transport','bicycle','자전거보관소','Bicycle storage area','This blue sign marks a place to leave bicycles.'],
    ['t06','transport','shelter','대피소','Shelter','A place to take shelter in an emergency. Follow the arrows on the sign.'],
    ['t07','transport','street','로','Road','Look at the last character of 북촌로. This suffix appears in many road names.'],
    ['t08','transport','street','대로','Avenue / main road','Look at the end of 삼일대로 on the right-hand sign.'],
    ['t09','transport','entrance','방문','Visit','Find 방문 on the second line of the welcome sign.'],
    ['t10','transport','entrance','환영합니다','Welcome','Part of 방문을 환영합니다: “We welcome your visit.”'],
    ['f01','food','cafe','커피','Coffee','The last two large characters on the café sign mean coffee.'],
    ['f02','food','cafe','스타벅스','Starbucks','A familiar brand written in Hangul. Read the large green letters from left to right.'],
    ['f03','food','cafe','일반음식점','General restaurant','Look at the small sign at the lower left. This label identifies the type of food business.'],
    ['f04','food','restaurants','전통찻집','Traditional teahouse','The large green letters on the middle floor advertise a traditional teahouse.'],
    ['f05','food','restaurants','찻집','Teahouse','A place to drink tea. Look at the last two characters of 전통찻집.'],
    ['f06','food','restaurants','전통주점','Traditional pub','The turquoise sign on the upper floor describes a traditional drinking place.'],
    ['f07','food','restaurants','생맥주','Draft beer','The sign beside 전통주점 advertises beer served on tap.'],
    ['f08','food','restaurants','맥주','Beer','Look for this word within 생맥주 on the upper floor.'],
    ['f09','food','restaurants','전통음식점','Traditional restaurant','Look at the smaller white writing on the red awning.'],
    ['f10','food','restaurants','인사동','Insadong','A neighborhood name that appears on the building’s signs. It helps you recognize the area.'],
    ['s01','shops','pharmacy','약국','Pharmacy','The last two large blue characters on the right identify a pharmacy.'],
    ['s02','shops','pharmacy','품절','Sold out','The large red word on the paper notice means the item is unavailable.'],
    ['s03','shops','pharmacy','마스크','Mask','The blue word directly above 품절 tells you which item is sold out.'],
    ['s04','shops','pharmacy','금일','Today','The word at the top of the paper notice means today, in a formal style.'],
    ['s05','shops','pharmacy','죄송합니다','We are sorry','The polite apology at the bottom of the sold-out notice.'],
    ['s06','shops','pharmacy','처방','Prescription','Look at the small white writing along the lower green strip.'],
    ['s07','shops','pharmacy','조제','Dispensing medicine','A pharmacy prepares medicine for a prescription. The word appears beside 처방.'],
    ['s08','shops','library','도서관','Library','The last three characters of 남산도서관 identify a library.'],
    ['s09','shops','library','남산도서관','Namsan Library','This directional sign points to the library, 300 meters away.'],
    ['s10','shops','restaurants','서점','Bookstore','Look at the narrow white sign near the upper right of the building.']
  ].map(([id,category,photo,korean,meaning,context])=>({id,category,photo,korean,meaning,context}))
};
