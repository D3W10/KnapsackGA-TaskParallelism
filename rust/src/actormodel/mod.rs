use std::any::Any;
use std::sync::{Arc, Mutex};
use std::sync::mpsc::{self, Receiver, Sender};
use std::thread;
use std::panic::{self, AssertUnwindSafe};

pub trait Actor: Send + Sync {
    fn receive(&mut self, message: Box<dyn Any + Send>);
}

#[derive(Clone)]
pub struct ActorRef {
    sender: Sender<Box<dyn Any + Send>>,
}

impl ActorRef {
    pub fn new(sender: Sender<Box<dyn Any + Send>>) -> Self {
        Self { sender }
    }

    pub fn tell<T: Any + Send>(&self, message: T) {
        let _ = self.sender.send(Box::new(message));
    }
}

pub struct ActorSystem {}

impl ActorSystem {
    pub fn new() -> Self {
        Self {}
    }

    pub fn actor_of(&self, actor: Box<dyn Actor>) -> ActorRef {
        let (tx, rx) = mpsc::channel();
        let actor_ref = ActorRef::new(tx);

        let actor = Arc::new(Mutex::new(actor));
        let rx = Arc::new(Mutex::new(rx));

        Self::submitter(actor, rx);

        actor_ref
    }

    fn submitter(actor: Arc<Mutex<Box<dyn Actor>>>, rx: Arc<Mutex<Receiver<Box<dyn Any + Send>>>>) {
        let actor_clone = actor.clone();
        let rx_clone = rx.clone();

        thread::spawn(move || {
            loop {
                let msg = {
                    let rx_lock = rx_clone.lock().unwrap();
                    match rx_lock.recv() {
                        Ok(m) => m,
                        Err(_) => return,
                    }
                };

                let actor_clone_inner = actor_clone.clone();
                let result = panic::catch_unwind(AssertUnwindSafe(move || {
                    let mut actor_lock = actor_clone_inner.lock().unwrap();
                    actor_lock.receive(msg);
                }));

                if let Err(_) = result {
                    println!("Actor panicked! Restarting...");
                }
            }
        });
    }
}