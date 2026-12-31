package com.tara.bolchi;

/** "with a guide how to use" (Tara, 30 Dec): every smart feature as "you do this, Bolchi shows this", in plain English. The same list draws the screen in the Bolchi app and the pictures she gets. */
final class Guide {
    private Guide() { }

    static final String FIRST = "Bolchi shows a small offer above the keys, where the word suggestions are. Tap it to use it, or just go on typing. Backspace right after a tap brings your old text back.";

    static final String TOOLS = "To open \u2728: tap the emoji key, then \u2728 in the bottom line of the emoji page.";

    /** One group: its name, then {what it is for, you do, Bolchi shows}. */
    static final class Group {
        final String name, note;
        final String[][] items;
        Group(String name, String note, String[][] items) { this.name = name; this.note = note; this.items = items; }
    }

    static final Group[] ALL = {
            new Group("Lakh, crore and zeros", "", new String[][]{
                    {"Read a big number", "Type 1000000", "10,00,000, with 6 zeros, 10 lakh or 0.1 crore"},
                    {"Write the zeros", "Type 10 lakh", "10,00,000 or 0.1 crore"},
                    {"Lakh to crore and back", "Type 250 lakh", "2,50,00,000 or 2.5 crore"},
                    {"No zeros to type", "Type Rs 25", "25 thousand, 25 lakh or 25 crore, to pick"},
                    {"The amount in words", "Type Rs 4512750", "45,12,750, and Forty-five Lakh Twelve Thousand Seven Hundred Fifty"},
            }),
            new Group("Salary and money", "", new String[][]{
                    {"A hike", "Type 10% hike on 45000", "49,500, and 4,500 more"},
                    {"Yearly pay to a month", "Type 12 LPA", "1,00,000 a month"},
                    {"Pay for part of a month", "Type 17 days salary 45000", "25,500 for a 30 day month, also for 31 and 26 days"},
                    {"Gratuity", "Type gratuity 45000 7 years", "1,81,731"},
                    {"Loan EMI", "Type emi 5 lakh 9% 5 years", "EMI 10,379 a month, and the interest in all"},
                    {"Add up a list", "Type auto 80, lunch 250, tea 40 total", "370"},
                    {"Split a bill", "Type 1840 split 4", "460 each"},
            }),
            new Group("Dates and time", "", new String[][]{
                    {"Reminder", "Type kal 11 tay call korbo", "Remind me, for tomorrow 11 AM. Your calendar opens, and you save it there"},
                    {"Date sums", "Type 60 days from 5 Jan", "The date 60 days later, with its day"},
                    {"Leave and working days", "Type from 5 Jan to 20 Jan", "All days, without Sundays, and Monday to Friday"},
                    {"Years since a date", "Type joined on 12 Jun 2019", "7 years 6 months"},
                    {"Hours", "Type 10:30 am to 6:15 pm", "7 hours 45 min"},
                    {"Time abroad", "Type 3 pm London time", "The time in India"},
                    {"Wrong day", "Type Monday 5 Jan when 5 Jan is a Tuesday", "A warning, and Write Tuesday"},
            }),
            new Group("Slips it catches", "", new String[][]{
                    {"Email", "Type an address ending in gmial.com", "Write gmail.com"},
                    {"Mobile number", "Type mobile 983001234", "A warning that a digit is missing"},
                    {"Aadhaar, PAN, GST, IFSC", "Type one with a wrong letter or digit", "A warning, with what looks wrong"},
                    {"Learns from you", "Correct the same word twice yourself", "Your own spelling the next time"},
                    {"Greetings", "In the morning, type good", "morning as the next word"},
            }),
            new Group("When you speak", "", new String[][]{
                    {"Sentences come out right", "Speak, then stop", "Wrong English is put right by itself, with full stop or question mark. Your Bengali words stay. It works best with your AI key"},
                    {"Change one word by voice", "Say Monday noy Tuesday", "An offer to change Monday to Tuesday"},
                    {"Speak a list", "Say point one call Rahul point two send file", "The same as a numbered list"},
            }),
            new Group("Make a message better", "", new String[][]{
                    {"Rewrite or change tone", "Write your message, tap \u21C4, then Rewrite it better or Change tone", "A new version, with the changes marked. Replace my text puts it in, Another brings a different one"},
                    {"Your message is already good", "Do the same with a message that needs nothing", "Already good. The button then says Keep my text"},
                    {"Bolchi is not sure", "Read the answer once more before you use it", "check: and what to look at, beside the answer"},
                    {"The AI gives only wrong answers", "Tap Try again, or leave it", "No good answer came. Your own text stays as it is"},
            }),
            new Group("Bolchi as your assistant", TOOLS, new String[][]{
                    {"Tell it whom to message", "In any box, say or type Rahul ke bolo kal sokale report ta pathate", "The names from your phone book. Tap one: the message is written, that WhatsApp chat opens with it, and you tap Send. The AI writes it when you have an AI key"},
                    {"Bolchi remembers", "Type mone rakho Rina didi anniversary 14 Feb and tap Remember", "Weeks later, type Rina didi anniversary kobe: You told me: 14 Feb, and Remind me. It stays on your phone. Not for passwords or bank details"},
                    {"Reply as me", "Take a screenshot of the chat, tap Share, choose Bolchi. Or open \u2728, then Reply as me", "Three answers in your own way of writing. Tap one, open the chat, and it waits above the keys. A screenshot needs your Google AI key"},
                    {"Hands free WhatsApp", "Open the Bolchi app and tap Open Hands free (or \u2728 on the keyboard, or the switch in the quick panel), allow it once, then Switch on before you drive or cook", "The WhatsApp messages that wait and each new one are read aloud. Say your answer, hear it back, and say haan or yes: only then it is sent. Say bondho koro to stop"},
                    {"Teach Bolchi my voice", "Open \u2728, tap Teach Bolchi my voice, and read 40 short lines aloud", "The words your phone mishears, like perol for payroll. They are put right when you speak. A word that is also a real word, like kal for call, stays as it is"},
            }),
            new Group("More smart tools", TOOLS, new String[][]{
                    {"Long message in two lines", "Copy the message, open \u2728, tap Sum up the message I copied", "What it says, and what is wanted from you. Needs your AI key"},
                    {"Ask a question", "Type the question in the box, open \u2728, tap Answer my question", "A short answer, which can be wrong. One tap puts it in place of your question. Needs your AI key"},
                    {"Read aloud", "Open \u2728, tap Read aloud", "You hear your message before you send it. With an empty box it reads the message you copied. Your phone needs a Bengali voice for Bengali, and Banglish needs the internet"},
                    {"Words from a photo", "Open \u2728, tap Take words from a photo, then a picture", "The words, ready to put in your message. English is read on the phone, Bengali and Hindi need your Google AI key"},
                    {"Voice note to text", "In WhatsApp hold the voice note, tap Share, choose Bolchi", "The words of the voice note, to read or copy. Needs your AI key"},
                    {"Lost message back", "An app closed while you typed? Open the same box again within 5 minutes", "Bring back, with the start of your message. For WhatsApp, mail and web pages, look in the list under \u2728 instead. Kept on your phone only, for 6 hours"},
                    {"Bengali meaning", "Tap in the middle of an English word you typed or pasted, like postpone", "postpone = \u09AA\u09BF\u099B\u09BF\u09AF\u09BC\u09C7 \u09A6\u09C7\u0993\u09AF\u09BC\u09BE. Office words need no internet, a rare word asks your AI"},
            }),
    };

    static final String LAST = "Don't want one of them? In the Bolchi app, under Smart offers, tap its line to switch it off.";
}
