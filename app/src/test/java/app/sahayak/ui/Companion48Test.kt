package app.sahayak.ui

import org.junit.Assert.*
import org.junit.Test
import app.sahayak.character.*

class Companion48Test {
 @Test fun ownerExamples(){
   val phrases=listOf("billu phn ki aawaz tez krdo","billu phn ki awz bdha do","billu phn ki ghnti tez krdo","billu phn ki ghnti bdha do","billu phn ki awaz sunai nhi de rhi","billu phn ki ghnti sunai nhi de rhi","बिल्लू फ़ोन की आवाज़ तेज़ कर दो","बिल्लू फोन की घंटी बढ़ा दो","फोन की घंटी सुनाई नहीं दे रही है","फोन की अवाज नही सुनाई दे रही","मीडिया की वॉल्यूम बढ़ाओ","घंटी तेज करो","रिंग टोन की आवाज तेज कर दो","आवाज बढ़ा दो","वॉल्यूम फुल कर दो","मोबाइल की आवाज बहुत धीमी है","गाने की आवाज बढ़ाओ","कॉल में आवाज सुनाई नहीं दे रही","फोन की घंटी बजने की आवाज तेज कर दो","increase the media volume","कॉल की आवाज़ बढ़ा दो","बिल्लू वॉल्यूम तेज करो","अलार्म की आवाज तेज कर दो")
   val misses=phrases.filter { BilluDialogue.key(it)!="max" }
   assertTrue(misses.joinToString("|"),misses.isEmpty())
 }
 @Test fun holds(){
   for (s in listOf("आवाज मत बढ़ाओ","फोन की घंटी तेज नहीं करनी","आवाज कम कर दो","आवाज कितनी है","फोन बंद कर दो","फोन की आवाज पचास पर करो","घंटी तेज कर दो और कॉल लगाओ","किसने कहा आवाज बढ़ा दो","मेरी आवाज सुनाई दे रही है क्या","नोटिफिकेशन की आवाज बढ़ाओ","बेटे को फोन करो","डांस वाला गाना लगाओ","run youtube","क्या तुमने आवाज बढ़ाई","बात करो लेकिन कॉल नहीं","क्या कर रहे हो और बैटरी बताओ","volume 40 percent","फोन की घंटी बंद करो","तेज मत करो","घंटी की आवाज कम करो","call papa","बिल्लू गाने बदलो","मेरी आवाज नहीं आ रही है")) assertNull(s,BilluDialogue.key(s))
   assertNull(BilluDialogue.prefer(listOf("घंटी तेज करो","घंटी तेज मत करो")))
   assertNull(BilluDialogue.prefer(listOf("डांस करो","डांस मत करो")))
 }
 @Test fun tricks(){
   for (s in listOf("billu dance","बिल्लू डांस करो","नाचो","डांस करके दिखाओ","billu naach","बिल्लू नाच के दिखाओ")) assertEquals(s,"dance",BilluDialogue.key(s))
   for (s in listOf("billu run","बिल्लू दौड़ो","भागो","दौड़ के दिखाओ","दौड़कर दिखाओ","billu daudo","रन करो")) assertEquals(s,"run",BilluDialogue.key(s))
   assertEquals(BilluAction.RUN,BilluCommandParser.parse("दौड़ो")?.action)
   assertEquals(BilluAction.DANCE,BilluCommandParser.parse("नाचो")?.action)
   assertEquals("noTrick",BilluDialogue.key("डांस मत करो"))
 }
 @Test fun social(){
   for(s in listOf("billu kya kr rhe ho","बिल्लू क्या कर रहे हो","क्या कर रहे हो तुम","billu kya kar rahe ho","बिल्लू तुम क्या कर रहे हो","क्या कर रहा है","क्या कर रहे हो?"))assertEquals(s,"doing",BilluDialogue.key(s))
   assertNotEquals(BilluDialogue.reply("doing",0),BilluDialogue.reply("doing",1))
   for(s in listOf("मुझसे बात करो","मेरा मन उदास है","मैं ठीक हूँ","तुम कौन हो","बिल्लू कैसे हो","कुछ सुनाओ","तुमने खाना खाया","मुझे हंसाओ"))assertNotNull(s,BilluDialogue.key(s))
 }
 @Test fun conversationalTurns(){
    assertEquals("nextStory", BilluDialogue.followUp("story","फिर क्या हुआ"))
    assertEquals("answer", BilluDialogue.followUp("riddle","पता नहीं"))
    assertEquals("right", BilluDialogue.followUp("riddle","तौलिया"))
    assertNull(BilluDialogue.followUp(null,"तौलिया"))
    assertNull(BilluDialogue.followUp("doing","कॉल करो"))
    assertNull(BilluDialogue.choose(listOf("जांचो")))
    assertEquals("max",BilluDialogue.key("फोन की आवाज नहीं आ रही"))
 }
}