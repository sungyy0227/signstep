// AI-generated storefront scenes. Each fictional scene teaches one photographed-style sign.
window.SignContent = {
  categories: [
    {id:'food',name:'Food & cafés',hint:'Order something delicious, wherever you wander.',icon:'cup',photo:'g01'},
    {id:'shops',name:'Shops & daily life',hint:'Little discoveries along Korean streets.',icon:'shop',photo:'g11'},
    {id:'places',name:'Culture & stays',hint:'Stay a little longer. Try something new.',icon:'spark',photo:'g15'}
  ],
  cards: [
    ['g01','food','커피','Coffee','A café sign. Step inside for a coffee.','Ikseon-dong · Seoul'],
    ['g02','food','빵집','Bakery','A shop that sells bread and baked treats.','Seongsu · Seoul'],
    ['g03','food','떡볶이','Spicy rice cakes','A popular Korean snack made with chewy rice cakes in a spicy sauce.','Hongdae · Seoul'],
    ['g04','food','김밥','Seaweed rice rolls','Rice and fillings rolled in seaweed, usually sliced into bite-sized pieces.','Gwangjang Market · Seoul'],
    ['g05','food','국수','Noodles','A noodle shop. The exact noodle dish depends on its menu.','Myeongdong · Seoul'],
    ['g06','food','비빔밥','Mixed rice with vegetables','A rice dish with vegetables and other toppings, mixed together before eating.','Hanok Village · Jeonju'],
    ['g07','food','만두','Dumplings','Filled dumplings that may be steamed, boiled, or fried.','Haeundae Market · Busan'],
    ['g08','food','삼겹살','Pork belly','A familiar Korean barbecue cut, often grilled at the table.','Market streets · Jeju'],
    ['g09','food','찻집','Teahouse','A place to sit down and enjoy tea.','Insadong · Seoul'],
    ['g10','food','횟집','Raw fish restaurant','A restaurant specializing in sliced raw fish and seafood.','Jagalchi · Busan'],
    ['g11','shops','서점','Bookstore','A shop selling books. Independent bookstores often have a small, curated selection.','Hwangnidan-gil · Gyeongju'],
    ['g12','shops','소품샵','Lifestyle & gift shop','A shop with small decorative items, stationery, and gifts.','Gamcheon · Busan'],
    ['g13','shops','기념품','Souvenirs','Keepsakes and gifts to remember your trip.','Dongmun Market · Jeju'],
    ['g14','shops','사진관','Photo studio','A studio where you can have portraits or other photographs taken.','Hongdae · Seoul'],
    ['g15','places','한복대여','Hanbok rental','A shop where you can rent traditional Korean clothing.','Seochon · Seoul'],
    ['g16','shops','편의점','Convenience store','A neighborhood shop for snacks, drinks, and everyday essentials.','Haeundae · Busan'],
    ['g17','shops','약국','Pharmacy','A place to buy medicine or ask a pharmacist for advice.','Myeongdong · Seoul'],
    ['g18','places','게스트하우스','Guesthouse','Small-scale accommodation for travelers.','Hanok streets · Seoul'],
    ['g19','shops','꽃집','Flower shop','A florist selling flowers, bouquets, and plants.','Mangwon · Seoul'],
    ['g20','places','공방','Craft workshop','A studio for making handmade items, sometimes offering classes.','Hanok streets · Jeonju']
  ].map(([id,category,korean,meaning,context,location])=>({id,category,photo:id,korean,meaning,context,location}))
};
