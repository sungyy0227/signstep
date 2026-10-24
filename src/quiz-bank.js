// English prompts for the four-choice vocabulary quiz (SRS 5.6). Drafted by AI; every prompt waits for human review.
// Japanese prompts arrive with the Android localisation phase.
(function(root,factory){
  if(typeof module==='object'&&module.exports)module.exports=factory();
  else root.SignQuizBank=factory();
})(typeof window!=='undefined'?window:this,function(){
  'use strict';
  const prompts={
    g01:['A drink made from roasted beans, served at cafés.','You need a caffeine boost before a long day of sightseeing.'],
    g02:['A shop that bakes and sells bread.','You want a fresh croissant for breakfast.'],
    g03:['Chewy rice cakes cooked in a spicy red sauce.','A friend wants to try a spicy street snack made with rice cakes.'],
    g04:['Rice and fillings rolled in seaweed and cut into slices.','You want a cheap rolled lunch you can eat on the train.'],
    g05:['Long strands made from flour, served in soup or cold.','You are craving a warm bowl of noodle soup.'],
    g06:['A bowl of rice topped with vegetables that you stir together before eating.','In Jeonju you want to try the city’s famous mixed rice bowl.'],
    g07:['Small parcels of dough filled with meat or vegetables.','You want some steamed dumplings as a quick snack.'],
    g08:['A thick cut of pork you grill at the table.','Your group wants Korean barbecue with grilled pork belly.'],
    g09:['A quiet place to sit and drink tea.','You want to try traditional Korean tea in Insadong.'],
    g10:['A restaurant serving sliced raw fish.','At a seaside market you want to eat fresh raw fish.'],
    g11:['A shop that sells books.','You are looking for a travel guide or a novel to read.'],
    g12:['A small shop with decorative items, stationery and cute goods.','You want to browse cute stationery and small home decor.'],
    g13:['Keepsakes you buy to remember a trip.','Before flying home, you want keychains and magnets from Jeju.'],
    g14:['A studio where your portrait is taken.','You need a passport photo taken.'],
    g15:['A shop that lends traditional Korean clothing for the day.','You want to wear traditional clothing while visiting a palace.'],
    g16:['A small 24-hour shop for snacks, drinks and essentials.','It is midnight and you need a bottle of water and a snack.'],
    g17:['A place where a pharmacist sells medicine.','You have a headache and want to ask a pharmacist for advice.'],
    g18:['Small, budget-friendly lodging for travelers.','You need a cheap place to sleep and meet other travelers.'],
    g19:['A shop selling flowers and bouquets.','You want to buy a bouquet for a friend’s birthday.'],
    g20:['A studio where people make handmade items.','You want to join a class and make your own pottery.']
  };
  const questions=Object.entries(prompts).flatMap(([cardId,[definition,situation]])=>[
    {id:cardId+'-def',cardId,type:'DEFINITION',prompt:definition,reviewStatus:'draft'},
    {id:cardId+'-sit',cardId,type:'SITUATION',prompt:situation,reviewStatus:'draft'}
  ]);
  // Words a learner could reasonably pick for each other's prompts; never offered as each other's distractors.
  const confusable=[['g01','g09'],['g12','g13'],['g12','g20']];
  return {questions,confusable};
});
